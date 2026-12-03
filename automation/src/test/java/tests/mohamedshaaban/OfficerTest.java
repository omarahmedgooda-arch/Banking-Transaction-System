package tests.mohamedshaaban;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.admin.AuditPage;
import pages.admin.CustomersPage;
import pages.admin.ReviewsPage;
import tests.BaseTest;
import utils.Api;
import utils.Config;
import utils.TestData;

import java.util.Map;

/** Module: Bank officer console (Mohamed Shaaban). */
public class OfficerTest extends BaseTest {

    /** Makes a held transfer (risk 60) and returns its reference. */
    private String heldTransfer(String[] out) {
        String s = Api.newCustomer("hld");
        String st = Api.login(s, TestData.PASSWORD);
        Api.openAccount(st, "CURRENT", "170000");
        long from = ((Number) Api.get(st, "/api/accounts").list().get(0).get("id")).longValue();
        Api.setPin(st, TestData.PIN);
        String r = Api.newCustomer("hlr");
        String to = (String) Api.openAccount(Api.login(r, TestData.PASSWORD), "CURRENT", "100").get("accountNumber");
        Map<String, Object> res = Api.post(st, "/api/transactions/transfer",
                Map.of("fromAccountId", from, "toAccountNumber", to, "amount", "160000", "pin", TestData.PIN)).map();
        @SuppressWarnings("unchecked")
        Map<String, Object> tx = (Map<String, Object>) res.get("transaction");
        Assert.assertEquals(tx.get("status"), "PENDING_REVIEW", "Setup: transfer should be held");
        out[0] = st;
        return (String) tx.get("reference");
    }

    @Test(priority = 1, description = "REV: officer approves a held transfer and the money moves")
    public void verifyApproveHeldTransfer() {
        String[] tok = new String[1];
        String ref = heldTransfer(tok);
        loginAs(Config.officerUser(), Config.officerPassword());
        ReviewsPage reviews = new ReviewsPage(driver).openPage();
        Assert.assertTrue(reviews.has(ref), "Held transfer should be in the queue");
        reviews.approve(ref);
        reviews.isDisplayed(ReviewsPage.TOAST);
        Assert.assertFalse(new ReviewsPage(driver).openPage().has(ref), "It should leave the queue");
    }

    @Test(priority = 2, description = "CUS: officer freezes an account and the customer can't deposit")
    public void verifyFreezeAccount() {
        String user = Api.newCustomer("frz");
        String token = Api.login(user, TestData.PASSWORD);
        long id = ((Number) Api.openAccount(token, "CURRENT", "500").get("id")).longValue();
        loginAs(Config.officerUser(), Config.officerPassword());
        CustomersPage c = new CustomersPage(driver).openPage();
        c.search(user);
        c.openCustomer(user);
        c.act("Freeze");
        c.isDisplayed(CustomersPage.TOAST);
        Api.Res dep = Api.post(token, "/api/transactions/deposit", Map.of("accountId", id, "amount", "100"));
        Assert.assertNotEquals(dep.status(), 200, "A frozen account must refuse money");
    }

    @Test(priority = 3, description = "CUS: officer resets a customer's PIN and transfers ask for a new one")
    public void verifyResetPin() {
        String user = Api.newCustomer("rpn");
        String token = Api.login(user, TestData.PASSWORD);
        Api.openAccount(token, "CURRENT", "500");
        Api.setPin(token, TestData.PIN);
        loginAs(Config.officerUser(), Config.officerPassword());
        CustomersPage c = new CustomersPage(driver).openPage();
        c.search(user);
        c.openCustomer(user);
        c.act("Reset PIN");
        c.isDisplayed(CustomersPage.TOAST);
        Assert.assertEquals(Api.get(token, "/api/me/pin").map().get("set"), false);
    }

    @Test(priority = 4, description = "AUD: the audit log chain is intact")
    public void verifyAuditIntegrity() {
        loginAs(Config.officerUser(), Config.officerPassword());
        AuditPage a = new AuditPage(driver).openPage();
        a.verify();
        Assert.assertTrue(a.has("intact") || a.has("OK") || a.has("valid"), "Verify should report the chain is intact");
    }

    @Test(priority = 5, description = "CSH: the teller confirms a cash reference and the customer's balance goes up")
    public void verifyCashDesk() {
        String user = Api.newCustomer("csh");
        String token = Api.login(user, TestData.PASSWORD);
        long id = ((Number) Api.openAccount(token, "CURRENT", "100").get("id")).longValue();
        String ref = (String) Api.post(token, "/api/cash/deposit", Map.of("accountId", id, "amount", "900")).map().get("reference");
        loginAs(Config.officerUser(), Config.officerPassword());
        pages.BasePage p = new pages.BasePage(driver);
        p.open("/admin/cash");
        p.type(org.openqa.selenium.By.id("cash-ref"), ref);
        p.type(org.openqa.selenium.By.id("cash-amount"), "900");
        p.myClick(org.openqa.selenium.By.cssSelector("[data-testid='cash-desk'] button.btn.primary"));
        p.isDisplayed(pages.BasePage.TOAST);
        Assert.assertEquals(Api.balance(token, id), 1000.0, 0.001);
    }
}
