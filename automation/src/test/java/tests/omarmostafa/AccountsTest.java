package tests.omarmostafa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.ProfilePage;
import pages.ResultPage;
import pages.TransferPage;
import tests.BaseTest;
import utils.Api;
import utils.Setup;
import utils.TestData;

import java.util.Map;

/** Omar Mostafa - Accounts (automates TC-ACC-01, 02, 08). */
public class AccountsTest extends BaseTest {

    @Test(description = "AUTO-ACC-01 | TC-ACC-01 | Verify that a customer can open a Savings account")
    public void verifyCustomerCanOpenSavingsAccount() {
        Setup.Customer c = Setup.customer("open", null, null, false);
        loginAs(c.username(), TestData.PASSWORD);
        ProfilePage profile = new ProfilePage(driver).openPage();
        profile.openAccount("Savings", "1000");
        profile.isDisplayed(ProfilePage.TOAST);
        Map<String, Object> a = Api.get(c.token(), "/api/accounts").list().get(0);
        Assert.assertEquals(a.get("type"), "SAVINGS");
        Assert.assertEquals(Double.parseDouble(String.valueOf(a.get("balance"))), 1000.0, 0.001);
    }

    @Test(description = "AUTO-ACC-02 | TC-ACC-02 | Verify that the Current account overdraft stops at -2,000")
    public void verifyOverdraftStopsAtMinus2000() {
        Setup.nightRuleOff();
        try {
            Setup.Customer c = Setup.customer("odr", "CURRENT", "6000", true);
            loginAs(c.username(), TestData.PASSWORD);
            TransferPage t = new TransferPage(driver).openPage();
            t.fillUsername("demo", "7990");
            t.send().enter(TestData.PIN);
            ResultPage r = new ResultPage(driver);
            String title = r.title();
            if (title.equals("Confirm it's you")) {
                // Fraud Guard: new receiver + almost the whole balance = 50 points, so it asks for the one-time code.
                r.enterCode(Api.latestCode(c.token()));
                title = r.titleAfterCode();
            }
            Assert.assertTrue(title.contains("done"), "First transfer goes through, got: " + title);
            Assert.assertEquals(Setup.balance(c), -1992.0, 0.001, "7,990 + 2 fee from 6,000");

            TransferPage t2 = new TransferPage(driver).openPage();
            t2.fillUsername("demo", "50");
            Assert.assertEquals(t2.errorText(), "Not enough balance. Available: EGP 8.00", "Going below -2,000 must be refused");
            Assert.assertEquals(Setup.balance(c), -1992.0, 0.001);
        } finally {
            Setup.nightRuleOn();
        }
    }

    @Test(description = "AUTO-ACC-03 | TC-ACC-08 | Verify that a frozen account cannot send money")
    public void verifyFrozenAccountCannotSend() {
        Setup.Customer c = Setup.customer("frz", "CURRENT", "1000", true);
        Api.post(Setup.officer(), "/api/admin/accounts/" + c.accountId() + "/freeze", Map.of());
        loginAs(c.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        Assert.assertTrue(t.getText(org.openqa.selenium.By.cssSelector("main")).contains("Frozen"), "From account shows Frozen");
        t.fillUsername("demo", "100");
        Assert.assertEquals(t.errorText(), "Choose an account.", "The frozen account cannot be chosen");
        // The server refuses it too, even if someone skips the screen.
        Api.Res r = Api.post(c.token(), "/api/transactions/transfer", Map.of("fromAccountId", c.accountId(), "toUsername", "demo",
                "amount", "100", "pin", TestData.PIN));
        Assert.assertTrue(r.body().contains("is frozen"), "Got: " + r.body());
        Assert.assertEquals(Setup.balance(c), 1000.0, 0.001);
    }
}
