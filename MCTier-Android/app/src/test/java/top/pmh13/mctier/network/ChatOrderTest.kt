package top.pmh13.mctier.network

import org.junit.Assert.assertEquals
import org.junit.Test
import top.pmh13.mctier.data.ChatMessage
import top.pmh13.mctier.data.orderedChatMessages

class ChatOrderTest {
    @Test
    fun rapidDesktopAndAndroidMessagesKeepSenderOrderAfterReversedDelivery() {
        val messages = (0..79).map { index ->
            ChatMessage("msg-player-${1800000000000L + index}${if (index % 2 == 0) "-uuid" else ""}", "player", "Player", "$index", 1800000000000L)
        }
        assertEquals(messages, orderedChatMessages(messages.reversed() + messages.first()))
    }

    @Test fun alternatingPrivateRepliesRespectArrivalDespiteClockSkew() {
        fun msg(from: String, to: String, time: Long) =
            ChatMessage("msg-$from-$time-uuid", from, from, "text", time, recipientId = to)
        val first = msg("desktop", "phone", 1800000080000L)
        val reply = msg("phone", "desktop", 1800000000000L)
        val last = msg("desktop", "phone", 1800000080001L)
        val expected = listOf(first, reply, last)
        assertEquals(expected, orderedChatMessages(expected + reply))
        assertEquals(expected, orderedChatMessages(listOf(last, reply, first)))
    }
}
