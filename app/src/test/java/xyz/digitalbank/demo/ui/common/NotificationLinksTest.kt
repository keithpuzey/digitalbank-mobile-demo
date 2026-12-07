package xyz.digitalbank.demo.ui.common

import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.annotations.Test

class NotificationLinksTest {

    @Test
    fun mapsWebLinksToAppScreens() {
        val expected = mapOf(
            "/billpay" to Destination.BILL_PAY,
            "/p2p" to Destination.SEND_MONEY_HISTORY,
            "/payments" to Destination.SEND_MONEY_HISTORY,
            "/goals" to Destination.GOALS,
            "/budgets" to Destination.BUDGETS,
            "/recurring" to Destination.RECURRING,
            "/disputes" to Destination.DISPUTES,
            "/loans" to Destination.LOANS,
            "/cards" to Destination.CARDS,
            "/statements" to Destination.STATEMENTS,
            "/account/checking-view" to Destination.ACCOUNTS,
            "/account/savings-view" to Destination.ACCOUNTS,
            "/home" to Destination.HOME,
            "/" to Destination.HOME,
        )
        expected.forEach { (link, destination) ->
            assertEquals(NotificationLinks.destinationFor(link), destination, link)
        }
    }

    @Test
    fun ignoresHostContextPathQueryAndCase() {
        assertEquals(NotificationLinks.destinationFor("https://dev.dbankdemo.com/bank/billpay?tab=history"), Destination.BILL_PAY)
        assertEquals(NotificationLinks.destinationFor("/bank/goals/"), Destination.GOALS)
        assertEquals(NotificationLinks.destinationFor(" /Disputes#12 "), Destination.DISPUTES)
        assertEquals(NotificationLinks.destinationFor("/p2p/P2P-123"), Destination.SEND_MONEY_HISTORY)
    }

    @Test
    fun unknownOrEmptyLinksHaveNoDestination() {
        assertNull(NotificationLinks.destinationFor(null))
        assertNull(NotificationLinks.destinationFor(""))
        assertNull(NotificationLinks.destinationFor("/admin/users"))
    }

    @Test
    fun destinationsLiveUnderTheExpectedTabs() {
        assertEquals(Destination.BILL_PAY.tab, Tab.PAY)
        assertEquals(Destination.SEND_MONEY_HISTORY.tab, Tab.PAY)
        assertEquals(Destination.GOALS.tab, Tab.PLAN)
        assertEquals(Destination.STATEMENTS.tab, Tab.PLAN)
        assertNull(Destination.CARDS.tab)
    }
}
