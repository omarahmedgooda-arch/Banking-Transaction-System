package tests.mohamedshaaban;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.LoginPage;
import pages.ResultPage;
import pages.TransferPage;
import pages.admin.CustomersPage;
import pages.admin.ReviewsPage;
import tests.BaseTest;
import utils.Api;
import utils.Config;
import utils.Setup;
import utils.TestData;

/** Mohamed Shaaban - Officer console (automates TC-CARD-12, 14, 17, 18). */
public class OfficerTest extends BaseTest {

    @Test(description = "AUTO-CARD-04 | TC-CARD-12 | Verify that a customer cannot use officer pages or APIs")
    public void verifyCustomerCannotUseOfficerFunctions() {
        Setup.Customer c = Setup.customer("cust", null, null, false);
        loginAs(c.username(), TestData.PASSWORD);
        driver.get(Config.baseUrl() + "/admin");
        new LoginPage(driver).wait.until(d -> !d.getCurrentUrl().contains("/admin"));
        Assert.assertFalse(driver.getCurrentUrl().contains("/admin"), "The admin page must not open");
        Api.Res r = Api.get(c.token(), "/api/admin/customers");
        Assert.assertEquals(r.status(), 403);
    }

    @Test(description = "AUTO-CARD-05 | TC-CARD-14 | Verify that the officer can lock and unlock a customer")
    public void verifyOfficerCanLockAndUnlock() {
        Setup.Customer c = Setup.customer("lck", null, null, false);
        loginAs(Config.officerUser(), Config.officerPassword());
        CustomersPage customers = new CustomersPage(driver).openPage();
        customers.search(c.username());
        customers.openCustomer(c.username());
        customers.act("Lock login");
        customers.isDisplayed(CustomersPage.TOAST);
        Assert.assertEquals(Api.post(null, "/api/auth/login", java.util.Map.of("username", c.username(), "password", TestData.PASSWORD)).status(), 423);
        customers.act("Unlock login");
        customers.isDisplayed(CustomersPage.TOAST);
        Assert.assertEquals(Api.post(null, "/api/auth/login", java.util.Map.of("username", c.username(), "password", TestData.PASSWORD)).status(), 200);
    }

    /** A transfer the Fraud Guard holds: new receiver + almost the whole balance + near the daily limit = 60 points. */
    private String[] heldTransfer() {
        Setup.Customer s = Setup.customer("hold", "CURRENT", "170000", true);
        Setup.Customer to = Setup.customer("holdr", "CURRENT", "100", false);
        loginAs(s.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(to.accountNumber(), "160000", null);
        t.send().enter(TestData.PIN);
        ResultPage r = new ResultPage(driver);
        Assert.assertEquals(r.title(), "Transfer on hold");
        String ref = r.reference();
        Assert.assertEquals(Api.held(s.token(), s.accountId()), 160002.0, 0.001, "160,000 + 2 fee is held, not sent");
        return new String[] {s.username(), String.valueOf(s.accountId()), s.token(), to.token(), String.valueOf(to.accountId()), ref};
    }

    @Test(description = "AUTO-CARD-06 | TC-CARD-17 | Verify that the officer can approve a held transfer")
    public void verifyOfficerCanApproveHeldTransfer() {
        Setup.nightRuleOff();
        try {
            String[] h = heldTransfer();
            loginAs(Config.officerUser(), Config.officerPassword());
            ReviewsPage reviews = new ReviewsPage(driver).openPage();
            Assert.assertTrue(reviews.has(h[5]), "Held transfer should be in the Review queue");
            reviews.approve(h[5]);
            reviews.isDisplayed(ReviewsPage.TOAST);
            Assert.assertEquals(Api.balance(h[3], Long.parseLong(h[4])), 160100.0, 0.001, "Receiver gets the money");
            Assert.assertEquals(Api.balance(h[2], Long.parseLong(h[1])), 9998.0, 0.001, "Sender paid 160,000 + 2 fee");
        } finally {
            Setup.nightRuleOn();
        }
    }

    @Test(description = "AUTO-CARD-07 | TC-CARD-18 | Verify that the officer can reject a held transfer")
    public void verifyOfficerCanRejectHeldTransfer() {
        Setup.nightRuleOff();
        try {
            String[] h = heldTransfer();
            loginAs(Config.officerUser(), Config.officerPassword());
            ReviewsPage reviews = new ReviewsPage(driver).openPage();
            reviews.reject(h[5]);
            reviews.isDisplayed(ReviewsPage.TOAST);
            Assert.assertEquals(Api.held(h[2], Long.parseLong(h[1])), 0.0, 0.001, "Held money is free again for the sender");
            Assert.assertEquals(Api.balance(h[2], Long.parseLong(h[1])), 170000.0, 0.001, "Sender keeps the full balance");
            Assert.assertEquals(Api.balance(h[3], Long.parseLong(h[4])), 100.0, 0.001, "Receiver gets nothing");
        } finally {
            Setup.nightRuleOn();
        }
    }
}
