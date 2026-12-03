package tests.omarahmed;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.LoginPage;
import pages.SecondStepPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: New-device check and remembered devices (Omar Ahmed). */
public class NewDeviceTest extends BaseTest {

    @Test(priority = 1, description = "SES: logging in from a new device asks for a second step")
    public void verifyNewDeviceAsksSecondStep() {
        String user = Api.newCustomer("dev");
        LoginPage login = new LoginPage(driver).openPage();
        login.login(user, TestData.PASSWORD);
        SecondStepPage step = new SecondStepPage(driver);
        Assert.assertEquals(step.title(), "New device");
    }

    @Test(priority = 2, description = "SES: a wrong second-step code is refused")
    public void verifyWrongSecondStepCode() {
        String user = Api.newCustomer("dev");
        new LoginPage(driver).openPage().login(user, TestData.PASSWORD);
        SecondStepPage step = new SecondStepPage(driver);
        step.chooseEmailCode();
        step.enterCode("000000");
        Assert.assertTrue(step.errorText().contains("Wrong code"));
    }

    @Test(priority = 3, description = "SES: after the code, 'remember this device' skips the step next time")
    public void verifyRememberDevice() {
        String user = Api.newCustomer("dev");
        new LoginPage(driver).openPage().login(user, TestData.PASSWORD);
        SecondStepPage step = new SecondStepPage(driver);
        step.chooseEmailCode();
        step.enterCode(step.testModeCode());
        step.waitForUrl("/");
        js("sessionStorage.clear();");
        LoginPage again = new LoginPage(driver).openPage();
        again.login(user, TestData.PASSWORD);
        Assert.assertTrue(new pages.HomePage(driver).isLoaded(), "Remembered device goes straight to home");
    }
}
