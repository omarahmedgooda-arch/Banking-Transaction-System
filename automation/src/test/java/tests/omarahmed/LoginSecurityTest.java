package tests.omarahmed;

import org.openqa.selenium.By;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.Test;
import pages.CompleteProfilePage;
import pages.LoginPage;
import pages.NotificationsPage;
import pages.ProfilePage;
import pages.SecondStepPage;
import tests.BaseTest;
import utils.Config;
import utils.Setup;
import utils.TestData;

/** Omar Ahmed - Login security (automates TC-AUTH-12, 15, 24). */
public class LoginSecurityTest extends BaseTest {

    @Test(description = "AUTO-AUTH-05 | TC-AUTH-12 | Verify that 3 wrong passwords lock the login for 15 minutes")
    public void verifyThreeWrongPasswordsLockLogin() {
        Setup.Customer c = Setup.customer("lock", null, null, false);
        LoginPage login = new LoginPage(driver).openPage();
        login.login(c.username(), "Wrong1234");
        Assert.assertEquals(login.errorText(), "Wrong username or password. 2 tries left.");
        login.openPage().login(c.username(), "Wrong1234");
        Assert.assertEquals(login.errorText(), "Wrong username or password. 1 try left.");
        login.openPage().login(c.username(), "Wrong1234");
        Assert.assertTrue(login.errorText().contains("Too many wrong passwords"), "3rd try should lock");
        login.openPage().login(c.username(), TestData.PASSWORD);
        Assert.assertTrue(login.errorText().contains("Too many wrong passwords"), "Correct password must be refused while locked");

        Setup.officerAction(c.username(), "unlock");
        loginAs(c.username(), TestData.PASSWORD);
        Assert.assertTrue(new NotificationsPage(driver).openPage().has("التالتة تابتة"), "Lock notification should be there");
    }

    @Test(description = "AUTO-AUTH-06 | TC-AUTH-15 | Verify that a new device must enter the email code")
    public void verifyNewDeviceMustEnterEmailCode() {
        String user = utils.Api.newCustomer("dev"); // a new browser has never seen this customer
        LoginPage login = new LoginPage(driver).openPage();
        login.login(user, TestData.PASSWORD);
        SecondStepPage step = new SecondStepPage(driver);
        Assert.assertTrue(step.isShown(), "New device screen should appear");
        Assert.assertTrue(step.getText(By.cssSelector("[data-testid='second-step']")).contains("*****"), "Email should be partly hidden");
        step.enterCode(step.testModeCode());
        login.waitForUrl("/");
        new ProfilePage(driver).openPage().logout();
        new LoginPage(driver).openPage().login(user, TestData.PASSWORD);
        Assert.assertFalse(new SecondStepPage(driver).isShown(), "The same browser should not be asked again");
        login.wait.until(d -> !d.getCurrentUrl().contains("/login"));
    }

    @Test(description = "AUTO-AUTH-07 | TC-AUTH-24 | Verify that a ready-made account must be completed before use")
    public void verifyReadyMadeAccountMustBeCompleted() {
        LoginPage login = new LoginPage(driver).openPage();
        login.loginSuccess("qa.youel", Config.teamPassword());
        CompleteProfilePage complete = new CompleteProfilePage(driver);
        if (!complete.isShown()) {
            throw new SkipException("qa.youel is already completed. Run reset-data first.");
        }
        login.open("/accounts");
        Assert.assertTrue(complete.isShown(), "Accounts must not open before completing");
        login.open("/transfer");
        Assert.assertTrue(complete.isShown(), "Transfer must not open before completing");

        String email = "youel_" + TestData.stamp() + "@test.com";
        complete.send(email, TestData.mobile());
        if (complete.codeAsked()) {
            complete.confirm(complete.testModeCode());
        }
        login.open("/accounts");
        Assert.assertFalse(complete.isShown(), "Accounts should open after completing");
        login.open("/transfer");
        Assert.assertFalse(complete.isShown(), "Transfer should open after completing");
        // A new browser (no remembered device) gets the New device screen with the new email partly hidden.
        java.util.Map<String, Object> step = (java.util.Map<String, Object>) utils.Api.post(null, "/api/auth/login",
                java.util.Map.of("username", "qa.youel", "password", Config.teamPassword())).map().get("step");
        Assert.assertEquals(step.get("emailHint"), email.substring(0, 2) + "*".repeat(email.indexOf('@') - 2) + "@test.com");
    }
}
