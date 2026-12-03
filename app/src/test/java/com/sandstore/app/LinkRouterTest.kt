package com.sandstore.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkRouterTest {
    @Test fun storePagesStayInside() {
        assertFalse(LinkRouter.shouldOpenExternally("https://sand-store.vercel.app/"))
        assertFalse(LinkRouter.shouldOpenExternally("https://sand-store.vercel.app/track.html?c=ABC123"))
        assertFalse(LinkRouter.shouldOpenExternally("https://sand-store.vercel.app/account.html"))
    }
    @Test fun whatsappOpensOutside() {
        assertTrue(LinkRouter.shouldOpenExternally("https://wa.me/201000000000?text=hi"))
        assertTrue(LinkRouter.shouldOpenExternally("https://api.whatsapp.com/send?phone=201000000000"))
    }
    @Test fun otherSitesOpenOutside() {
        assertTrue(LinkRouter.shouldOpenExternally("https://www.instagram.com/sand"))
        assertTrue(LinkRouter.shouldOpenExternally("http://example.com"))
    }
    @Test fun nonWebSchemesOpenOutside() {
        assertTrue(LinkRouter.shouldOpenExternally("tel:01000000000"))
        assertTrue(LinkRouter.shouldOpenExternally("mailto:x@y.com"))
        assertTrue(LinkRouter.shouldOpenExternally("intent://scan/#Intent;scheme=zxing;end"))
    }
    @Test fun relativeAndBrokenStayInside() {
        assertFalse(LinkRouter.shouldOpenExternally("/track.html"))
        assertFalse(LinkRouter.shouldOpenExternally("not a url"))
    }
}
