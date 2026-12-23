/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.model

import android.app.PendingIntent
import com.victhorcaius.colorisland.util.deliverReply
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class CardLinksTest {










}

class OtpCodesTest {
    private fun find(text: String, title: String = "", bigText: String = "") = OtpCodes.find(title, text, bigText)

    private fun action(title: String, intent: Boolean = true, input: Boolean = false) =
        IslandNotificationAction(title, if (intent) mockk<PendingIntent>() else null, hasRemoteInput = input)

    private fun card(
        text: String,
        vararg actions: IslandNotificationAction,
        mode: IslandMode = IslandMode.Notification,
        system: IslandNotificationAction? = null
    ) = IslandNotification(
        packageName = "pkg", appName = "Messages", title = "Bank", text = text, timeMillis = 0L,
        actionIntents = actions.toList(), mode = mode, systemCopyAction = system
    )

    @Test
    fun `a code in Vietnamese`() {
        assertEquals("482913", find("Mã xác nhận của bạn là 482913"))
        assertEquals("5521", find("5521 la ma xac thuc Zalo cua ban"))
        assertNull(find("Đơn 482913 đã được gửi đi"))
    }

    @Test
    fun codeSources() {
        val cases = listOf(
            "Your verification code is 483920. Valid for 10 minutes." to "483920",
            "OTP: 1234 do not share it" to "1234",
            "123456 is your verification code" to "123456"
        )
        for ((text, expected) in cases) {
            assertEquals(text, expected, find(text))
        }

        assertEquals("552211", find("552211", title = "Your login code"))
        assertEquals("552211", find("", bigText = "Your OTP is 552211"))
    }

    @Test
    fun codeFalsePositives() {
        val cases = listOf(
            "Your security code is 123 456" to "123456",
            "G-123456 is your Google verification code" to "123456",
            "OTP for txn of Rs 1500 on your card is 739201" to "739201",
            "OTP for payment of ₹1,500.00 is 739201" to "739201",
            "Your OTP request for Rs 1500 was received" to null,
            "Meet at 5, room 4821" to null,
            "Use promo code 2024 for 20% off" to null,
            "Call us on 9876543210 to verify" to null,
            "Verification pending for orders 4821 and 9917" to null,
            "${SENT_REPLY_LABEL}my OTP is 123456" to null
        )
        for ((text, expected) in cases) {
            assertEquals(text, expected, find(text))
        }
    }

    @Test fun recognisesTheAppsOwnCopyButton() {
        assertTrue(OtpCodes.isCopyAction(action("Copy code")))
        assertTrue(OtpCodes.isCopyAction(action("Copy OTP")))
        assertTrue(OtpCodes.isCopyAction(action("Copiar código")))
        assertTrue(OtpCodes.isCopyAction(action("Copy")))
        assertFalse(OtpCodes.isCopyAction(action("Copy link")))
        assertFalse(OtpCodes.isCopyAction(action("Mark as read")))
        assertFalse(OtpCodes.isCopyAction(action("Copy code", intent = false)))
        assertFalse(OtpCodes.isCopyAction(action("Copy code", input = true)))
    }

    @Test
    fun systemCopyAction() {
        val copy = action("Copy code")
        val appActionChip = OtpCodes.chipFor(card("Your OTP is 483920", action("Mark as read"), copy))
        assertSame(copy, (appActionChip as OtpChip.AppAction).action)

        val disabledChip = OtpCodes.chipFor(card("Your OTP is 483920", system = action("Copy code")), useAssistant = false)
        assertEquals("483920", (disabledChip as OtpChip.Detected).code)
    }

    @Test
    fun otpChipEligibility() {
        assertTrue(OtpCodes.chipFor(card("See the app", action("Copy code"))) is OtpChip.AppAction)

        val chip = OtpCodes.chipFor(card("Your OTP is 483920", action("Mark as read")))
        assertEquals("483920", (chip as OtpChip.Detected).code)

        assertNull(OtpCodes.chipFor(card("Just a chat message")))
        assertNull(OtpCodes.chipFor(card("Your OTP is 483920", mode = IslandMode.Timer)))

        val system = action("Copy code")
        val androidActionApp = action("Copy OTP")
        assertSame(system, (OtpCodes.chipFor(card("Your OTP is 483920", system = system)) as OtpChip.SystemAction).action)
        assertSame(androidActionApp, (OtpCodes.chipFor(card("Your OTP is 483920", androidActionApp, system = system)) as OtpChip.AppAction).action)

        assertNull(OtpCodes.chipFor(card("Your OTP is 483920", action("Copy code")), enabled = false))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReplyDeliveryTest {
    private val intent = mockk<PendingIntent>()

    private fun replyAction(pendingIntent: PendingIntent? = intent) = IslandNotificationAction(
        title = "Reply", pendingIntent = pendingIntent, remoteInputKey = "text", hasRemoteInput = true
    )

    @Test fun successfulSendReportsSuccess() {
        var sentTo: PendingIntent? = null
        assertTrue(replyAction().deliverReply { sentTo = it })
        assertEquals(intent, sentTo)
    }

    @Test fun missingActionIsNotSent() {
        var called = false
        assertFalse((null as IslandNotificationAction?).deliverReply { called = true })
        assertFalse(called)
    }

    @Test fun missingIntentIsNotSent() {
        var called = false
        assertFalse(replyAction(pendingIntent = null).deliverReply { called = true })
        assertFalse(called)
    }

    @Test fun cancelledIntentIsNotReportedAsSent() {
        assertFalse(replyAction().deliverReply { throw PendingIntent.CanceledException() })
    }

    @Test fun anyFailureWhileSendingIsNotReportedAsSent() {
        assertFalse(replyAction().deliverReply { throw SecurityException("blocked") })
    }
}

class ReplyDraftsTest {
    @Test
    fun draftIsKeptPerNotification() {
        val d = ReplyDrafts()
        d.set("a", "hello")
        d.set("b", "other")
        assertEquals("hello", d.get("a"))
        assertEquals("other", d.get("b"))
        assertEquals("", d.get("c"))
    }

    @Test
    fun emptyTextRemovesTheDraft() {
        val d = ReplyDrafts()
        d.set("a", "hello")
        d.set("a", "")
        assertEquals("", d.get("a"))
    }

    @Test
    fun clearEndsTheDraft() {
        val d = ReplyDrafts()
        d.set("a", "hello")
        d.clear("a")
        assertEquals("", d.get("a"))
    }

    @Test
    fun draftsOfGoneNotificationsAreForgotten() {
        val d = ReplyDrafts()
        d.set("a", "keep")
        d.set("b", "drop")
        d.retainOnly(setOf("a"))
        assertEquals("keep", d.get("a"))
        assertEquals("", d.get("b"))
    }
}

class ReplyTargetTest {
    private val pi = mockk<PendingIntent>()

    private fun action(title: String, input: Boolean, intent: PendingIntent? = pi) = IslandNotificationAction(
        title = title, pendingIntent = intent, hasRemoteInput = input
    )

    @Test fun firstActionThatTakesTextIsTheTarget() {
        val actions = listOf(action("Reply", false), action("Reply", true), action("Other", true))
        assertEquals(actions[1], actions.replyTarget())
    }

    @Test fun aPlainReplyButtonIsNoTarget() {
        assertNull(listOf(action("Reply", false), action("Mute", false)).replyTarget())
    }

    @Test fun anActionWithoutIntentIsNoTarget() {
        assertNull(listOf(action("Reply", true, intent = null)).replyTarget())
    }

    @Test fun onlyTextActionsOpenTheReplyBox() {
        assertTrue(action("Reply", true).opensReplyBox())
        assertFalse(action("Reply", false).opensReplyBox())
        assertFalse(action("Reply", true, intent = null).opensReplyBox())
        assertFalse(action("Mute", false).opensReplyBox())
    }

    @Test fun noActionsNoTarget() {
        assertNull(emptyList<IslandNotificationAction>().replyTarget())
    }
}

class SentReplyTest {
    private fun card(text: String, big: String = "") = IslandNotification(
        key = "k", packageName = "p", appName = "a", title = "Sam", text = text, timeMillis = 0L, bigText = big
    )

    @Test fun addsToShortAndLongText() {
        val c = card("Hello").withSentReply("  Hi back ")
        assertEquals("You: Hi back", c.text)
        assertEquals("Hello\nYou: Hi back", c.bigText)
    }

    @Test fun keepsExistingHistory() {
        val c = card("Two", big = "One\nTwo").withSentReply("Three")
        assertEquals("One\nTwo\nYou: Three", c.bigText)
    }

    @Test fun blankMessageChangesNothing() {
        val c = card("Hello")
        assertEquals(c, c.withSentReply("   "))
    }

    @Test fun secondReplyStacks() {
        val c = card("Hello").withSentReply("a").withSentReply("b")
        assertEquals("Hello\nYou: a\nYou: b", c.bigText)
    }

    @Test fun sendingClearsTheSuggestedChips() {
        val c = card("Hello").copy(suggestedReplies = listOf("Ok", "Thanks")).withSentReply("Ok")
        assertEquals(emptyList<String>(), c.suggestedReplies)
    }

    @Test fun repliedCardHidesItsOldSuggestionsAndTheEcho() {
        val r = RepliedCards(graceMs = 6000L)
        r.markReplied("k", nowMs = 10_000L)
        assertTrue(r.hidesSuggestions("k", postTimeMs = 9_000L))
        assertTrue(r.hidesSuggestions("k", postTimeMs = 15_000L))
    }

    @Test fun aLaterMessageOnTheSameKeyGetsSuggestionsAgain() {
        val r = RepliedCards(graceMs = 6000L)
        r.markReplied("k", nowMs = 10_000L)
        assertFalse(r.hidesSuggestions("k", postTimeMs = 16_001L))
    }

    @Test fun otherCardsAndForgottenOnesAreNotHidden() {
        val r = RepliedCards(graceMs = 6000L)
        r.markReplied("k", nowMs = 10_000L)
        assertFalse(r.hidesSuggestions("other", postTimeMs = 9_000L))
        r.forget("k")
        assertFalse(r.hidesSuggestions("k", postTimeMs = 9_000L))
    }
}

