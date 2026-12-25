package com.appsonlab.watchmongplayer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.appsonlab.watchmongplayer.data.network.NetworkAuthentication
import com.appsonlab.watchmongplayer.data.network.PinnedHostKey
import com.appsonlab.watchmongplayer.data.storage.PrivateFields
import com.appsonlab.watchmongplayer.data.storage.ProtectedPreferences
import com.appsonlab.watchmongplayer.data.storage.WatchmongStore
import com.appsonlab.watchmongplayer.domain.model.NetworkProtocol
import com.jcraft.jsch.HostKeyRepository
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlayReleaseProtectionTest {
    @Test fun plaintextCredentialsAndEmbeddedUserInfoAreRejected() {
        for (protocol in listOf(NetworkProtocol.FTP, NetworkProtocol.WEBDAV)) {
            assertNotNull(NetworkAuthentication.problem(protocol, "nas.test", "alice", "", ""))
            assertNotNull(NetworkAuthentication.problem(protocol, "nas.test", "", "secret", ""))
            assertNull(NetworkAuthentication.problem(protocol, "nas.test", "", "", ""))
        }
        for (protocol in listOf(NetworkProtocol.FTPS, NetworkProtocol.WEBDAVS, NetworkProtocol.SMB))
            assertNull(NetworkAuthentication.problem(protocol, "nas.test", "alice", "secret", ""))
        assertNotNull(NetworkAuthentication.problem(NetworkProtocol.URL_STREAM, "https://alice:sample@nas.test/file", "", "", ""))
    }

    @Test fun sshRequiresTheExactOutOfBandPin() {
        val actual = "test server public key".toByteArray()
        val expected = MessageDigest.getInstance("SHA-256").digest(actual)
        val pin = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(expected)
        assertArrayEquals(expected, NetworkAuthentication.fingerprint(pin))
        assertNull(NetworkAuthentication.fingerprint("SHA256:invalid"))
        assertNotNull(NetworkAuthentication.problem(NetworkProtocol.SFTP, "nas.test", "alice", "sample", ""))
        val repository = PinnedHostKey(expected)
        assertEquals(HostKeyRepository.OK, repository.check("nas.test",actual))
        assertEquals(HostKeyRepository.CHANGED, repository.check("nas.test","rotated key".toByteArray()))
    }

    @Test fun migrationPreservesFoldersAndCredentialsAndDoesNotGrantConsent() = runBlocking {
        val dir = Files.createTempDirectory("wm-play-protection").toFile()
        val file = dir.resolve("store.preferences_pb")
        var job = Job()
        val secret = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val fields = PrivateFields { secret }
        fun raw(migrate: Boolean) = PreferenceDataStoreFactory.create(
            migrations = if (migrate) listOf(fields) else emptyList(), scope = CoroutineScope(job + Dispatchers.IO), produceFile = { file })
        val token = stringPreferencesKey("os_jwt")
        val servers = stringPreferencesKey("network_sources_json")
        val fakeToken = "local-test-token-private"
        val fakePassword = "local-test-password-private"
        try {
            raw(false).edit {
                it[token] = fakeToken
                it[servers] = """[{"id":"source","name":"Movies","host":"nas.test","password":"$fakePassword","shareOrPath":"/Film"}]"""
                it[booleanPreferencesKey("network_auto_posters")] = true
                it[androidx.datastore.preferences.core.stringSetPreferencesKey("indexed_poster_sources")] = setOf("source")
            }
            job.cancelAndJoin()
            job=Job()
            val disk=raw(true)
            val secured=ProtectedPreferences(disk, fields)
            val app=WatchmongStore(secured)
            val state = app.stateFlow.first()
            assertEquals(fakePassword, state.networkSources.single().password)
            assertEquals("/Film", state.networkSources.single().shareOrPath)
            assertEquals(fakeToken, state.openSubtitlesJwt)
            assertFalse(state.networkAutoPosters)
            assertFalse(disk.data.first().contains(token))
            assertFalse(disk.data.first().contains(servers))
            val diskText=file.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(diskText.contains(fakePassword))
            assertFalse(diskText.contains(fakeToken))
            app.setNetworkAutoPosters(true)
            app.saveOpenSubtitlesAuth(null,null)
            job.cancelAndJoin()
            job=Job()
            val reopened = WatchmongStore(ProtectedPreferences(raw(true), fields)).stateFlow.first()
            assertNull(reopened.openSubtitlesJwt)
            assertEquals(fakePassword, reopened.networkSources.single().password)
            assertTrue(reopened.networkAutoPosters)
        } finally {
            job.cancelAndJoin()
            dir.deleteRecursively()
        }
        Unit
    }
}
