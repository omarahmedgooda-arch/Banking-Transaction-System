package tests.omarmostafa;

import org.openqa.selenium.By;
import org.testng.Assert;
import org.testng.annotations.Test;
import pages.TransferPage;
import tests.BaseTest;
import utils.Setup;
import utils.TestData;

/** Omar Mostafa - Transfers (automates TC-ACC-09, 10, 14, 15). */
public class TransferTest extends BaseTest {

    private static final By TITLE = By.cssSelector("main h1");

    @Test(description = "AUTO-ACC-04 | TC-ACC-09 | Verify that a transfer by username shows the receiver's name before sending")
    public void verifyTransferByUsernameShowsName() {
        Setup.Customer c = Setup.customer("usr", "CURRENT", "1000", true);
        loginAs(c.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillUsername("demo", "100");
        Assert.assertTrue(t.reviewText().contains("Demo C."), "The receiver's name should show before sending");
        t.send().enter(TestData.PIN);
        t.waitForText(TITLE, "done");
        Assert.assertEquals(Setup.balance(c), 898.0, 0.001, "100 + 2 fee");
    }

    @Test(description = "AUTO-ACC-05 | TC-ACC-10 | Verify a transfer by account number")
    public void verifyTransferByAccountNumber() {
        Setup.Customer c = Setup.customer("num", "CURRENT", "1000", true);
        Setup.Customer to = Setup.customer("rcv", "CURRENT", "100", false);
        loginAs(c.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(to.accountNumber(), "100", null);
        Assert.assertTrue(t.reviewText().contains(to.accountNumber().substring(to.accountNumber().length() - 4)), "Last 4 digits should show");
        t.send().enter(TestData.PIN);
        t.waitForText(TITLE, "done");
        Assert.assertEquals(Setup.balance(to), 200.0, 0.001);
    }

    @Test(description = "AUTO-ACC-06 | TC-ACC-14 | Verify the daily transfer limit")
    public void verifyDailyTransferLimit() {
        Setup.settings("daily_transfer_limit", "1000");
        try {
            Setup.Customer c = Setup.customer("day", "CURRENT", "5000", true);
            loginAs(c.username(), TestData.PASSWORD);
            TransferPage t = new TransferPage(driver).openPage();
            t.fillUsername("demo", "1000");
            t.send().enter(TestData.PIN);
            t.waitForText(TITLE, "done");
            TransferPage t2 = new TransferPage(driver).openPage();
            t2.fillUsername("demo", "1");
            t2.send().enter(TestData.PIN);
            Assert.assertEquals(t2.errorText(), "Daily transfer limit is EGP 1,000.00. You can still send EGP 0.00 today.");
            Assert.assertEquals(Setup.balance(c), 3998.0, 0.001, "Only the first 1,000 + 2 fee left the account");
        } finally {
            Setup.settings("daily_transfer_limit", "200000");
        }
    }

    @Test(description = "AUTO-ACC-07 | TC-ACC-15 | Verify that a failed transfer does not change any balance")
    public void verifyFailedTransferChangesNoBalance() {
        Setup.Customer c = Setup.customer("low", "SAVINGS", "150", true);
        Setup.Customer to = Setup.customer("lowr", "CURRENT", "100", false);
        loginAs(c.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(to.accountNumber(), "200", null);
        Assert.assertEquals(t.errorText(), "Not enough balance. Available: EGP 150.00");
        Assert.assertEquals(Setup.balance(c), 150.0, 0.001);
        Assert.assertEquals(Setup.balance(to), 100.0, 0.001);
    }
}
