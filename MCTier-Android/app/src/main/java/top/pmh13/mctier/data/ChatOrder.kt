package top.pmh13.mctier.data

private val messageTimePattern = Regex("^(\\d{13})(?:-|$)")

fun chatOrderTime(message: ChatMessage): Long {
    val prefix = "msg-${message.playerId}-"
    if (!message.id.startsWith(prefix)) return message.timestamp
    return messageTimePattern.find(message.id.removePrefix(prefix))?.groupValues?.get(1)?.toLongOrNull()
        ?: message.timestamp
}

// Each device has a different clock. Reorder only the slots belonging to
// one sender in one conversation, keeping arrival order for timestamp ties.
fun orderedChatMessages(messages: List<ChatMessage>): List<ChatMessage> {
    val unique = messages.distinctBy { it.id }
    val streams = unique.groupBy { it.playerId to it.recipientId }
        .mapValues { (_, rows) -> rows.sortedBy(::chatOrderTime).iterator() }
    return unique.map { streams.getValue(it.playerId to it.recipientId).next() }.takeLast(500)
}
