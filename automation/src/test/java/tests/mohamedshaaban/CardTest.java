package tests.mohamedshaaban;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.CardPage;
import pages.ExpensesPage;
import pages.ShopPage;
import tests.BaseTest;
import utils.Setup;
import utils.TestData;

import java.util.Map;

/** Mohamed Shaaban - Ershein card and shop (automates TC-CARD-02, 04, 07). */
public class CardTest extends BaseTest {

    @Test(description = "AUTO-CARD-01 | TC-CARD-02 | Verify that the full card details show only after the PIN")
    public void verifyCardDetailsOnlyAfterPin() {
        Setup.Customer c = Setup.customer("card", "CURRENT", "1000", true);
        loginAs(c.username(), TestData.PASSWORD);
        CardPage card = new CardPage(driver).openPage();
        Assert.assertTrue(card.number().startsWith("••••"), "Only the last 4 digits before the PIN");
        Assert.assertEquals(card.cvv(), "•••");
        card.show().enter(TestData.PIN);
        card.wait.until(d -> card.number().matches("[\\d ]{19}"));
        Assert.assertTrue(card.number().replace(" ", "").startsWith("981820"), "Full number after the PIN");
        Assert.assertTrue(card.cvv().matches("\\d{3}"), "CVV after the PIN");
    }

    @Test(description = "AUTO-CARD-02 | TC-CARD-04 | Verify that a frozen card is declined and works again after unfreezing")
    public void verifyFrozenCardIsDeclined() {
        Setup.Customer c = Setup.customer("frzc", "CURRENT", "2000", true);
        Map<String, Object> details = Setup.card(c.token(), TestData.PIN);
        loginAs(c.username(), TestData.PASSWORD);
        CardPage card = new CardPage(driver).openPage();
        card.freezeOrUnfreeze();
        ShopPage shop = new ShopPage(driver).openPage();
        shop.pay("bill", (String) details.get("number"), (String) details.get("expiry"), (String) details.get("cvv"));
        Assert.assertTrue(shop.error().contains("Card frozen"), "Frozen card should be declined");

        new CardPage(driver).openPage().freezeOrUnfreeze();
        ShopPage shop2 = new ShopPage(driver).openPage();
        shop2.pay("bill", (String) details.get("number"), (String) details.get("expiry"), (String) details.get("cvv"));
        shop2.confirm(shop2.testModeCode());
        Assert.assertTrue(shop2.paid(), "Payment should be approved after unfreezing");
    }

    @Test(description = "AUTO-CARD-03 | TC-CARD-07 | Verify a shop payment with the correct code")
    public void verifyShopPaymentWithCorrectCode() {
        Setup.Customer c = Setup.customer("shop", "CURRENT", "2000", true);
        Map<String, Object> details = Setup.card(c.token(), TestData.PIN);
        loginAs(c.username(), TestData.PASSWORD);
        ShopPage shop = new ShopPage(driver).openPage();
        shop.pay("grocery", (String) details.get("number"), (String) details.get("expiry"), (String) details.get("cvv"));
        Assert.assertTrue(shop.codeAsked(), "3-D Secure code should be asked");
        shop.confirm(shop.testModeCode());
        Assert.assertTrue(shop.paid(), "Payment should be approved");
        Assert.assertEquals(Setup.balance(c), 1360.0, 0.001, "2,000 - 640");
        Assert.assertTrue(new ExpensesPage(driver).openPage().hasExpense("Nile Hyper"), "Expense from Nile Hyper should be added");
    }
}
