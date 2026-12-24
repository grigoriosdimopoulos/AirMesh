package com.airmesh

import org.junit.Assert.assertEquals
import org.junit.Test

/** Many people switch off all animations of their phone. Nothing may depend on one that never runs. */
class StillPhoneTest : AppTest(animations = false) {

    @Test
    fun worksWithoutAnimations() {
        moveInAs("Nikos")
        val ariadne = Friend("Ariadne", world)
        ariadne.meet(app)
        openRadar()
        tap(string(R.string.presence_linked))
        awaitText(string(R.string.write_hint))
        pass(100)
        send("No wings needed")
        until("the message arrived") { ariadne.inbox.size == 1 }
        assertEquals("No wings needed", ariadne.inbox.single().text)
        awaitMark(R.string.state_delivered)
        ariadne.write("Nikos", "Still here")
        awaitText("Still here")
        press(R.string.back)
        tap(string(R.string.tab_stats))
        pass(500)
        tap(string(R.string.tab_chats))
        awaitText("Still here")
    }
}
