package tests.omarmostafa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.AccountsPage;
import pages.AtmPage;
import pages.MovePage;
import pages.ProfilePage;
import pages.ReceiptPage;
import pages.ResultPage;
import tests.BaseTest;
import utils.Api;
import utils.Config;
import utils.TestData;

import java.util.Map;

/** Module: Open account, add money (cash / card), cardless ATM, statement and receipt (Omar Mostafa). */
public class AccountsTest extends BaseTest {

    @Test(priority = 1, description = "OPN: open a savings account with a first deposit")
    public void verifyOpenAccount() {
        loginAs(Api.newCustomer("opn"), TestData.PASSWORD);
        ProfilePage p = new ProfilePage(driver).openPage();
        p.openAccount("Savings", "2000");
        p.isDisplayed(ProfilePage.TOAST);
        Assert.assertEquals(p.accountCount(), 1, "One account should be listed");
    }

    @Test(priority = 2, description = "DEP: a cash deposit only reaches the balance after the teller confirms the reference")
    public void verifyCashDepositNeedsTeller() {
        String user = Api.newCustomer("dep");
        String token = Api.login(user, TestData.PASSWORD);
        long id = ((Number) Api.openAccount(token, "CURRENT", "1000").get("id")).longValue();
        loginAs(user, TestData.PASSWORD);
        String ref = new MovePage(driver).openDeposit().cashReference("750");
        Assert.assertTrue(ref.matches("D\\d{9}"), "Reference looks like D123456789");
        Assert.assertEquals(Api.balance(token, id), 1000.0, 0.001, "Nothing is added before the teller confirms");
        String officer = Api.login(Config.officerUser(), Config.officerPassword());
        Api.Res r = Api.post(officer, "/api/admin/cash/confirm", Map.of("reference", ref, "amount", "750"));
        Assert.assertEquals(r.status(), 200, r.body());
        Assert.assertEquals(Api.balance(token, id), 1750.0, 0.001);
    }

    @Test(priority = 3, description = "DEP: card top-up asks for a 3-D Secure code, then adds the money")
    public void verifyCardTopUp() {
        String user = Api.newCustomer("crd");
        String token = Api.login(user, TestData.PASSWORD);
        long id = ((Number) Api.openAccount(token, "CURRENT", "100").get("id")).longValue();
        loginAs(user, TestData.PASSWORD);
        MovePage move = new MovePage(driver).openDeposit();
        move.cardTopUp("500", "4242 4242 4242 4242", "12/30", "123");
        Assert.assertTrue(move.threeDsShown(), "3-D Secure step should show");
        move.approve3ds(Api.latestCode(token));
        Assert.assertTrue(move.resultText().contains("500.00"));
        Assert.assertEquals(Api.balance(token, id), 600.0, 0.001);
    }

    @Test(priority = 4, description = "DEP: a declined test card is refused")
    public void verifyDeclinedCard() {
        String user = Api.newCustomer("crd");
        Api.openAccount(Api.login(user, TestData.PASSWORD), "CURRENT", "100");
        loginAs(user, TestData.PASSWORD);
        MovePage move = new MovePage(driver).openDeposit();
        move.cardTopUp("500", "4000 0000 0000 0002", "12/30", "123");
        Assert.assertTrue(move.errorText().contains("declined"));
    }

    @Test(priority = 5, description = "WDR: cardless ATM code holds the money, and the ATM pays it out")
    public void verifyCardlessAtm() {
        String user = Api.newCustomer("atm");
        String token = Api.login(user, TestData.PASSWORD);
        long id = ((Number) Api.openAccount(token, "CURRENT", "3000").get("id")).longValue();
        Api.setPin(token, TestData.PIN);
        loginAs(user, TestData.PASSWORD);
        String code = new MovePage(driver).openWithdraw().atmCode("500", TestData.PIN);
        Assert.assertTrue(code.matches("\\d{6}"));
        AtmPage atm = new AtmPage(driver).openPage();
        atm.withdraw(Api.phone(token), code);
        Assert.assertTrue(atm.cash().contains("500.00"));
        Assert.assertEquals(Api.balance(token, id), 2500.0, 0.001);
    }

    @Test(priority = 6, description = "WDR: the ATM only gives multiples of 100")
    public void verifyAtmMultiplesOf100() {
        String user = Api.newCustomer("atm");
        Api.openAccount(Api.login(user, TestData.PASSWORD), "CURRENT", "3000");
        loginAs(user, TestData.PASSWORD);
        MovePage move = new MovePage(driver).openWithdraw();
        move.submitOnly("250");
        Assert.assertTrue(move.errorText().contains("100"));
    }

    @Test(priority = 7, description = "ACT: the opening deposit shows in activity and its receipt can be shared as a picture")
    public void verifyActivityAndReceipt() {
        String user = Api.newCustomer("act");
        Api.openAccount(Api.login(user, TestData.PASSWORD), "CURRENT", "1200");
        loginAs(user, TestData.PASSWORD);
        AccountsPage accounts = new AccountsPage(driver).openPage();
        Assert.assertTrue(accounts.recentHas("Opening deposit"));
        accounts.openFirstRecent();
        ReceiptPage receipt = new ResultPage(driver).openReceipt();
        Assert.assertTrue(receipt.row("Amount").contains("1,200.00"));
        Assert.assertTrue(receipt.shareButtonShown());
    }
}
