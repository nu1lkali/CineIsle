package app.marlboroadvance.mpvex.domain.network

/**
 * AList 服务端**能在线解压**的扩展名（小写、不含点）。
 *
 * 口径 = AList 的 `internal/archive/tool` 注册表 + `public/archive_extensions` 公开接口。
 * 用它的两个地方：
 * 1. 长按菜单决定给不给「在线解压」入口（给了点下去服务端也会回错，不如不给）；
 * 2. 拿到服务端真实列表前的兜底（`AlistClient.archiveExtensions()` 能问到时以服务端为准，
 *    因为不同版本支持面不一样 —— 服务端裁剪过工具链时，本地表会把不支持的格式也点亮）。
 */
val NETWORK_ARCHIVE_EXTENSIONS: Set<String> =
  setOf(
    "zip",
    "7z",
    "rar",
    "tar",
    "gz",
    "tgz",
    "bz2",
    "tbz2",
    "xz",
    "txz",
    "zst",
    "tzst",
    "iso",
    "cab",
    "arj",
    "lzh",
    "lha",
    "br",
    "lz4",
    "z",
  )

/**
 * 这个条目是不是「可在线解压的压缩包」。
 *
 * @param extensions 可解压扩展名集合（小写、不含点）。默认用 [NETWORK_ARCHIVE_EXTENSIONS]；
 *   调用方拿到服务端 `public/archive_extensions` 之后应传服务端那一份。
 */
fun NetworkFile.isArchive(
  extensions: Set<String> = NETWORK_ARCHIVE_EXTENSIONS,
): Boolean = !isDirectory && name.fileExtension() in extensions
