package tests.omarahmed;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.HomePage;
import pages.LoginPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: Login, session and lockout (Omar Ahmed). */
public class LoginTest extends BaseTest {

    @Test(priority = 1, description = "LOG: valid username and password open the home page")
    public void verifyLoginWithValidData() {
        String user = Api.newCustomer("log");
        HomePage home = new LoginPage(driver).openPage().loginSuccess(user, TestData.PASSWORD);
        Assert.assertTrue(home.isLoaded(), "Home page should open after login");
    }

    @Test(priority = 2, description = "LOG: wrong password shows an error and clears the password box")
    public void verifyWrongPasswordShowsError() {
        String user = Api.newCustomer("log");
        LoginPage login = new LoginPage(driver).openPage();
        login.login(user, "Wrong2026x");
        Assert.assertTrue(login.errorText().toLowerCase().contains("password"), "Error should talk about the password");
        Assert.assertEquals(login.passwordValue(), "", "Password box should be cleared");
    }

    @Test(priority = 3, description = "LOG: empty fields are not sent")
    public void verifyEmptyFieldsValidation() {
        LoginPage login = new LoginPage(driver).openPage();
        login.login("", "");
        Assert.assertEquals(login.errorText(), "Enter your username and password.");
    }

    @Test(priority = 4, description = "LOG: 3 wrong passwords lock the login (التالتة تابتة)")
    public void verifyLockAfterThreeWrongPasswords() {
        String user = Api.newCustomer("lock");
        LoginPage login = new LoginPage(driver).openPage();
        for (int i = 0; i < 3; i++) {
            login.login(user, "Wrong2026x");
            login.errorText();
        }
        Assert.assertTrue(login.errorText().contains("locked"), "Third wrong password should lock the login");
        login.login(user, TestData.PASSWORD);
        Assert.assertTrue(login.errorText().contains("locked"), "Even the right password is refused while locked");
    }

    @Test(priority = 5, description = "SES: log out ends the session and protected pages go back to login")
    public void verifyLogout() {
        String user = Api.newCustomer("out");
        loginAs(user, TestData.PASSWORD);
        new pages.ProfilePage(driver).openPage().logout();
        new LoginPage(driver).waitForUrl("/login");
        driver.get(utils.Config.baseUrl() + "/accounts");
        new LoginPage(driver).waitForUrl("/login");
        Assert.assertTrue(driver.getCurrentUrl().endsWith("/login"));
    }
}
