package app.stackview.reader.feature.discovery

/** 漫画/小说首页共享数据模型（两个首页独立 VM，模型同形）。 */
data class DiscoverySection(
    val title: String,
    val items: List<DiscoveryItem>,
)

data class DiscoveryItem(
    val itemId: String,
    val title: String,
    val coverUrl: String,
    val badge: String,
    val updatedText: String,
    val extra: String,
)