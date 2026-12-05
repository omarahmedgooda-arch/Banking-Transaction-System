package tests.omarmostafa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.ResultPage;
import pages.TransferPage;
import tests.BaseTest;
import utils.Api;
import utils.Setup;
import utils.TestData;

/** Omar Mostafa - Fraud Guard one-time code (automates TC-ACC-22, 23). 3 quick transfers ask for a code. */
public class FraudGuardTest extends BaseTest {

    private Setup.Customer thirdQuickTransfer() {
        Setup.Customer c = Setup.customer("otp", "CURRENT", "1000", true);
        Setup.transfer(c, "demo", "20");
        Setup.transfer(c, "demo", "20");
        loginAs(c.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillUsername("demo", "20");
        t.send().enter(TestData.PIN);
        return c;
    }

    @Test(description = "AUTO-ACC-08 | TC-ACC-22 | Verify that the correct one-time code completes the transfer")
    public void verifyCorrectCodeCompletesTransfer() {
        Setup.Customer c = thirdQuickTransfer();
        ResultPage r = new ResultPage(driver);
        Assert.assertEquals(r.title(), "Confirm it's you");
        double before = Setup.balance(c);
        double demoBefore = demoBalance();
        r.enterCode(Api.latestCode(c.token()));
        Assert.assertTrue(r.titleAfterCode().contains("done"), "The transfer should complete");
        Assert.assertEquals(Setup.balance(c), before - 22, 0.001, "Sender pays 20 + 2 fee");
        Assert.assertEquals(demoBalance(), demoBefore + 20, 0.001, "demo receives 20");
    }

    @Test(description = "AUTO-ACC-09 | TC-ACC-23 | Verify that a wrong or expired one-time code cancels the transfer")
    public void verifyWrongCodeCancelsTransfer() {
        Setup.Customer c = thirdQuickTransfer();
        ResultPage r = new ResultPage(driver);
        Assert.assertEquals(r.title(), "Confirm it's you");
        double before = Setup.balance(c);
        r.enterCode("000000");
        Assert.assertEquals(r.errorText(), "Wrong code. 2 tries left.");
        r.enterCode("000000");
        r.wait.until(d -> r.errorText().equals("Wrong code. 1 try left."));
        r.enterCode("000000");
        Assert.assertEquals(r.titleAfterCode(), "Transfer cancelled", "The transfer should be cancelled");
        Assert.assertEquals(Setup.balance(c), before, 0.001, "No money should be taken");

        // Expired code: wait more than 2 minutes, then even the correct code cancels the transfer.
        Setup.Customer c2 = thirdQuickTransfer();
        ResultPage r2 = new ResultPage(driver);
        Assert.assertEquals(r2.title(), "Confirm it's you");
        double before2 = Setup.balance(c2);
        new org.openqa.selenium.support.ui.WebDriverWait(driver, java.time.Duration.ofSeconds(180))
                .until(d -> d.findElement(org.openqa.selenium.By.tagName("main")).getText().contains("Code expired"));
        r2.enterCode(Api.latestCode(c2.token()));
        Assert.assertEquals(r2.titleAfterCode(), "Transfer cancelled", "An expired code should cancel the transfer");
        Assert.assertEquals(Setup.balance(c2), before2, 0.001, "No money should be taken");
    }

    /** demo's Current account balance (the receiver of the quick transfers). */
    private double demoBalance() {
        String token = Api.login("demo", utils.Config.teamPassword());
        for (java.util.Map<String, Object> a : Api.get(token, "/api/accounts").list()) {
            if ("CURRENT".equals(a.get("type"))) {
                return Double.parseDouble(String.valueOf(a.get("balance")));
            }
        }
        throw new IllegalStateException("demo has no Current account");
    }
}
