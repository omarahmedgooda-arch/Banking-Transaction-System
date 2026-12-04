package tests.omarahmed;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.ChangePasswordPage;
import pages.HomePage;
import pages.SettingsPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: Password, settings and the first-visit guide (Omar Ahmed). */
public class AccountSettingsTest extends BaseTest {

    @Test(priority = 1, description = "PWD: wrong current password is refused")
    public void verifyWrongCurrentPassword() {
        loginAs(Api.newCustomer("pwd"), TestData.PASSWORD);
        ChangePasswordPage page = new ChangePasswordPage(driver).openPage();
        page.change("Wrong2026x", "Newpass2026x", "Newpass2026x");
        Assert.assertEquals(page.errorText(), "Your current password is not correct.");
    }

    @Test(priority = 2, description = "PWD: new password works and the old one stops working")
    public void verifyChangePassword() {
        String user = Api.newCustomer("pwd");
        loginAs(user, TestData.PASSWORD);
        new ChangePasswordPage(driver).openPage().change(TestData.PASSWORD, "Newpass2026x", "Newpass2026x");
        new ChangePasswordPage(driver).isDisplayed(ChangePasswordPage.TOAST);
        Assert.assertEquals(Api.post(null, "/api/auth/login", java.util.Map.of("username", user, "password", TestData.PASSWORD)).status(), 401,
                "Old password should be refused");
        Assert.assertNotNull(Api.login(user, "Newpass2026x"), "New password should work");
    }

    @Test(priority = 3, description = "SET: switching to Arabic turns the whole app right-to-left")
    public void verifyArabicLanguage() {
        loginAs(Api.newCustomer("lang"), TestData.PASSWORD);
        SettingsPage s = new SettingsPage(driver).openPage();
        s.arabic();
        Assert.assertEquals(s.pageLanguage(), "ar");
        Assert.assertEquals(s.pageDirection(), "rtl");
        s.english();
        Assert.assertEquals(s.pageDirection(), "ltr");
    }

    @Test(priority = 4, description = "ONB: the guided tour explains the home page and can be replayed")
    public void verifyGuidedTour() {
        loginAs(Api.newCustomer("tour"), TestData.PASSWORD);
        HomePage home = new HomePage(driver);
        home.isLoaded();
        home.startTour();
        Assert.assertTrue(home.tourTitle().startsWith("Welcome to Ershak"));
        for (int i = 0; i < 10 && home.tourVisible(); i++) {
            home.tourNext();
        }
        Assert.assertFalse(home.tourVisible(), "Tour should close after the last step");
    }
}
