package tests.mohamedhany;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.MessagesPage;
import pages.NotificationsPage;
import pages.ResultPage;
import pages.TransferPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

import java.util.Map;

/** Module: Fraud Guard, the code (OTP) and holds (Mohamed Hany). */
public class FraudGuardTest extends BaseTest {

    private String[] setUp(String money) {
        String s = Api.newCustomer("frd");
        String st = Api.login(s, TestData.PASSWORD);
        String acc = String.valueOf(((Number) Api.openAccount(st, "CURRENT", money).get("id")).longValue());
        Api.setPin(st, TestData.PIN);
        String r = Api.newCustomer("frr");
        Map<String, Object> ra = Api.openAccount(Api.login(r, TestData.PASSWORD), "CURRENT", "100");
        return new String[] {s, st, acc, (String) ra.get("accountNumber")};
    }

    @Test(priority = 1, description = "OTP: a first big transfer (5,000+) asks for a code that is NOT shown on the same screen")
    public void verifyOtpNotOnSameScreen() {
        String[] d = setUp("20000");
        loginAs(d[0], TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(d[3], "6000", null);
        t.send().enter(TestData.PIN);
        ResultPage r = new ResultPage(driver);
        Assert.assertEquals(r.title(), "Confirm it's you");
        String code = Api.latestCode(d[1]);
        Assert.assertFalse(r.codeShownOnScreen(code), "The code must not be on the transfer screen");
        r.enterCode(code);
        Assert.assertTrue(r.title().contains("done"));
    }

    @Test(priority = 2, description = "OTP: the code arrives in the phone messages page")
    public void verifyCodeInPhoneMessages() {
        String[] d = setUp("20000");
        loginAs(d[0], TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(d[3], "6000", null);
        t.send().enter(TestData.PIN);
        new ResultPage(driver).title();
        String code = Api.latestCode(d[1]);
        Assert.assertTrue(new MessagesPage(driver).openPage().latestMessage().contains(code));
    }

    @Test(priority = 3, description = "HLD: risk 60+ holds the transfer; 'It was me' is asked in Notifications, not on the transfer screen")
    public void verifyHoldAsksInNotifications() {
        String[] d = setUp("170000");
        loginAs(d[0], TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(d[3], "160000", null);
        t.send().enter(TestData.PIN);
        ResultPage r = new ResultPage(driver);
        Assert.assertEquals(r.title(), "Transfer on hold");
        Assert.assertFalse(r.hasItWasMeButton(), "No 'It was me' button on the same screen");
        NotificationsPage n = new NotificationsPage(driver).openPage();
        Assert.assertTrue(n.pendingQuestionShown(), "Notifications should ask 'Was this you?'");
        n.answerItWasMe();
        n.isDisplayed(NotificationsPage.TOAST);
    }
}
