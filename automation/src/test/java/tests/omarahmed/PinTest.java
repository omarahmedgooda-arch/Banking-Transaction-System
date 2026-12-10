package tests.omarahmed;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.CreatePinPage;
import pages.PinPadPage;
import pages.ProfilePage;
import pages.TransferPage;
import tests.BaseTest;
import utils.Api;
import utils.Setup;
import utils.TestData;

/** Omar Ahmed - Transfer PIN (automates TC-AUTH-27, 28, 30). A new customer chooses the PIN right after the first login. */
public class PinTest extends BaseTest {

    @Test(description = "AUTO-AUTH-08 | TC-AUTH-27 | Verify that a valid PIN can be set")
    public void verifyValidPinCanBeSet() {
        Setup.Customer c = Setup.customer("pin", "CURRENT", "1000", false);
        loginAs(c.username(), TestData.PASSWORD);
        CreatePinPage pin = new CreatePinPage(driver);
        Assert.assertTrue(pin.isShown(), "The Create PIN page should open before anything else");
        pin.open("/transfer");
        Assert.assertTrue(pin.isShown(), "Transfer must not open before the PIN is set");
        pin.create(TestData.PASSWORD, "482913", "482913");
        pin.waitForUrl("/transfer");
        Assert.assertEquals(new ProfilePage(driver).openPage().pinStatus(), "Set");

        TransferPage t = new TransferPage(driver).openPage();
        t.fillUsername("demo", "10");
        Assert.assertTrue(t.send().isOpen(), "The PIN pad should ask for the PIN");
    }

    @Test(description = "AUTO-AUTH-09 | TC-AUTH-28 | Verify that weak PINs are refused")
    public void verifyWeakPinsAreRefused() {
        Setup.Customer c = Setup.customer("wpin", null, null, false);
        loginAs(c.username(), TestData.PASSWORD);
        String[][] cases = {{"111111", "Don't use the same digit 6 times."}, {"123456", "Don't use a straight run like 123456."},
                {"654321", "Don't use a straight run like 123456."}, {"12345", "The PIN must be 6 digits."}};
        for (String[] c2 : cases) {
            CreatePinPage pin = new CreatePinPage(driver);
            pin.open("/create-pin");
            Assert.assertTrue(pin.isShown());
            pin.create(TestData.PASSWORD, c2[0], c2[0]);
            Assert.assertEquals(pin.errorText(), c2[1], c2[0]);
        }
        Assert.assertEquals(((java.util.Map<?, ?>) Api.get(c.token(), "/api/me").map().get("user")).get("needsPin"), Boolean.TRUE,
                "No PIN should be saved");
        Assert.assertTrue(new CreatePinPage(driver).isShown(), "The customer stays on the Create PIN page");
    }

    @Test(description = "AUTO-AUTH-10 | TC-AUTH-30 | Verify that 3 wrong PINs lock the PIN")
    public void verifyThreeWrongPinsLockThePin() {
        Setup.Customer c = Setup.customer("plock", "CURRENT", "1000", true);
        loginAs(c.username(), TestData.PASSWORD);
        TransferPage t = new TransferPage(driver).openPage();
        t.fillUsername("demo", "10");
        PinPadPage pad = t.send();
        pad.enter("000001");
        Assert.assertEquals(pad.error(), "Wrong PIN. 2 tries left.");
        pad.enter("000001");
        Assert.assertEquals(pad.error(), "Wrong PIN. 1 try left.");
        pad.enter("000001");
        // The third wrong PIN closes the pad and the lock message shows at the top of the page.
        Assert.assertEquals(lockMessage(t), "Wrong PIN 3 times. Transfers are paused for 15 minutes.");

        TransferPage again = new TransferPage(driver).openPage();
        again.fillUsername("demo", "10");
        PinPadPage pad2 = again.send();
        pad2.enter(TestData.PIN);
        Assert.assertEquals(lockMessage(again), "Wrong PIN 3 times. Transfers are paused for 15 minutes.",
                "The correct PIN must be refused while locked");
        Assert.assertEquals(Setup.balance(c), 1000.0, 0.001, "No money should leave");
    }

    /** Waits until the page shows the lock message (the pad's "1 try left" can still be on screen for a moment). */
    private String lockMessage(TransferPage page) {
        return page.wait.until(d -> {
            String e = page.errorText();
            return e.contains("paused") ? e : null;
        });
    }
}
