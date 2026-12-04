package tests.mohamedhany;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.PinPadPage;
import pages.ResultPage;
import pages.TransferPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

import java.util.Map;

/** Module: Transfers, transfer PIN and username transfer (Mohamed Hany). */
public class TransferTest extends BaseTest {

    /** A sender with a PIN and money, and a receiver with a current account. */
    private record People(String sender, String senderToken, long senderAccount, String receiver, String receiverToken,
                          long receiverAccount, String receiverNumber) {
    }

    private People people(String senderMoney) {
        String s = Api.newCustomer("snd");
        String st = Api.login(s, TestData.PASSWORD);
        long sa = ((Number) Api.openAccount(st, "CURRENT", senderMoney).get("id")).longValue();
        Api.setPin(st, TestData.PIN);
        String r = Api.newCustomer("rcv");
        String rt = Api.login(r, TestData.PASSWORD);
        Map<String, Object> ra = Api.openAccount(rt, "CURRENT", "100");
        return new People(s, st, sa, r, rt, ((Number) ra.get("id")).longValue(), (String) ra.get("accountNumber"));
    }

    @Test(priority = 1, description = "TRF: transfer with the right PIN moves amount + EGP 2 fee")
    public void verifyTransferWithPin() {
        People p = people("3000");
        loginAs(p.sender(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(p.receiverNumber(), "500", "Rent QA");
        t.send().enter(TestData.PIN);
        Assert.assertTrue(new ResultPage(driver).title().contains("done"));
        Assert.assertEquals(Api.balance(p.senderToken(), p.senderAccount()), 2498.0, 0.001, "Sender: 3000 - 500 - 2 fee");
        Assert.assertEquals(Api.balance(p.receiverToken(), p.receiverAccount()), 600.0, 0.001, "Receiver: 100 + 500");
    }

    @Test(priority = 2, description = "TRF: a wrong PIN is refused and no money moves")
    public void verifyWrongPin() {
        People p = people("3000");
        loginAs(p.sender(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(p.receiverNumber(), "500", null);
        PinPadPage pad = t.send();
        pad.enter("135791");
        Assert.assertTrue(pad.error().contains("Wrong PIN"), "Should say the PIN is wrong");
        Assert.assertEquals(Api.balance(p.senderToken(), p.senderAccount()), 3000.0, 0.001, "No money should move");
    }

    @Test(priority = 3, description = "USR: transfer by username shows the receiver's name before sending")
    public void verifyUsernameTransferShowsShortName() {
        People p = people("2000");
        loginAs(p.sender(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillUsername(p.receiver(), "100");
        Assert.assertTrue(t.reviewText().contains("QA R."), "Review should show only the short name (QA R.) to protect privacy");
    }

    @Test(priority = 4, description = "TRF: sending more than balance + overdraft (current account: 400 + 2,000) is refused")
    public void verifyNotEnoughBalance() {
        People p = people("400");
        loginAs(p.sender(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(p.receiverNumber(), "5000", null);
        Assert.assertTrue(t.errorText().contains("Not enough balance"));
    }

    @Test(priority = 5, description = "SCM: a transfer note like 'prize fee' shows the scam warning and nothing is sent")
    public void verifyScamWarning() {
        People p = people("3000");
        loginAs(p.sender(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillNumber(p.receiverNumber(), "300", "prize fee");
        t.send().enter(TestData.PIN);
        Assert.assertTrue(t.isPresent(org.openqa.selenium.By.cssSelector("[data-testid='scam-warning']")), "Scam warning should show");
        Assert.assertEquals(Api.balance(p.senderToken(), p.senderAccount()), 3000.0, 0.001, "Nothing sent yet");
    }
}
