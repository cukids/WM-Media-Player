package com.appsonlab.watchmongplayer.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class ThemeFolderSelection(val id: String, val name: String)

data class ThemeFolderOption(
    val selection: ThemeFolderSelection,
    val location: String,
    val sourceType: MediaSourceType,
    val videoCount: Int
)

fun List<MediaItem>.inThemeFolder(selection: ThemeFolderSelection?): List<MediaItem> =
    if (selection == null) this else filter { media ->
        val folder = media.themeFolderId() ?: return@filter false
        folder == selection.id || (media.sourceType == MediaSourceType.NETWORK &&
            (folder.startsWith(selection.id + "/") || selection.id == media.networkFolderPrefix()))
    }

fun List<MediaItem>.themeFolderOptions(): List<ThemeFolderOption> =
    groupBy { it.themeFolderId() }.mapNotNull { (id, videos) ->
        if (id == null) return@mapNotNull null
        val item = videos.first()
        val location = item.networkParentFolder()
        val name = when (item.sourceType) {
            MediaSourceType.LOCAL -> item.folderLabel.ifBlank { "기기 폴더" }
            else -> item.folderLabel.trimEnd('/', '\\').replace('\\', '/').substringAfterLast('/')
                .ifBlank { location?.substringAfterLast('/')?.ifBlank { "공유 폴더" } ?: item.sourceLabel }
        }
        val detail = if (item.sourceType == MediaSourceType.LOCAL) {
            item.localFilePath?.substringBeforeLast('/', "")?.takeIf(String::isNotBlank) ?: "이 기기"
        } else {
            listOfNotNull(item.sourceLabel.takeIf(String::isNotBlank), location?.takeIf(String::isNotBlank))
                .joinToString(" · ")
        }
        ThemeFolderOption(ThemeFolderSelection(id, name), detail, item.sourceType, videos.size)
    }.sortedWith(compareBy<ThemeFolderOption> { it.sourceType != MediaSourceType.LOCAL }
        .thenBy { it.selection.name.lowercase() }.thenBy { it.location.lowercase() })

private fun MediaItem.themeFolderId(): String? {
    if (sourceType == MediaSourceType.LOCAL) return folderBucketId?.takeIf(String::isNotBlank)?.let { "local:$it" }
    val prefix = networkFolderPrefix() ?: return null
    return prefix + (networkParentFolder() ?: return null)
}

private fun MediaItem.networkFolderPrefix(): String? =
    networkSourceId?.let { "network:${it.length}:$it:" }

private fun MediaItem.networkParentFolder(): String? {
    if (sourceType != MediaSourceType.NETWORK) return null
    return networkRemotePath?.takeIf(String::isNotBlank)?.replace('\\', '/')
        ?.trim('/')?.substringBeforeLast('/', "") ?: folderLabel.takeIf(String::isNotBlank)
}

enum class ThemeSourceFilter(val key: String, val label: String) {
    ALL("all", "전체"),
    LOCAL("local", "로컬"),
    NETWORK("network", "네트워크"),
    FAVORITES("favorites", "즐겨찾기")
}
