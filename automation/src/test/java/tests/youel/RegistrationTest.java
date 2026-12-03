package tests.youel;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.RegisterPage;
import pages.SecondStepPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: Registration (Youel). */
public class RegistrationTest extends BaseTest {

    @Test(priority = 1, description = "REG: a new customer can register with valid data")
    public void verifyRegisterWithValidData() {
        String u = TestData.username("reg");
        RegisterPage page = new RegisterPage(driver).openPage();
        page.fill("Youel Tester", TestData.email(u), TestData.mobile(), u, TestData.PASSWORD);
        page.submit();
        SecondStepPage step = new SecondStepPage(driver);
        Assert.assertEquals(step.title(), "Confirm your e-mail", "A new account must confirm its e-mail");
        step.enterCode(step.testModeCode());
        page.waitForUrl("/profile");
        Assert.assertTrue(driver.getCurrentUrl().contains("/profile"), "After the code the profile opens to open the first account");
    }

    @Test(priority = 5, description = "REG: the same Gmail inbox with dots or +alias can't open a second account")
    public void verifyEmailAliasRefused() {
        String first = TestData.username("ali");
        String mail = first.replace(".", "") + "@gmail.com";
        Api.Res r = Api.post(null, "/api/auth/register", java.util.Map.of("fullName", "Alias One", "email", mail,
                "phone", TestData.mobile(), "username", first, "password", TestData.PASSWORD));
        Assert.assertEquals(r.status(), 201, r.body());
        String u = TestData.username("ali");
        RegisterPage page = new RegisterPage(driver).openPage();
        page.fill("Alias Two", mail.replace("@", "+second@"), TestData.mobile(), u, TestData.PASSWORD);
        page.submit();
        Assert.assertTrue(page.errorText().contains("already exists"));
    }

    @Test(priority = 2, description = "REG: a username that is already taken is refused")
    public void verifyDuplicateUsername() {
        String taken = Api.newCustomer("dup");
        RegisterPage page = new RegisterPage(driver).openPage();
        page.fill("Youel Tester", TestData.email(TestData.username("x")), TestData.mobile(), taken, TestData.PASSWORD);
        page.submit();
        Assert.assertTrue(page.errorText().contains("already taken"));
    }

    @Test(priority = 3, description = "REG: a non-Egyptian phone number is refused")
    public void verifyInvalidPhone() {
        String u = TestData.username("reg");
        RegisterPage page = new RegisterPage(driver).openPage();
        page.fill("Youel Tester", TestData.email(u), "0123", u, TestData.PASSWORD);
        page.submit();
        Assert.assertTrue(page.fieldError("phone").contains("Egyptian"));
    }

    @Test(priority = 4, description = "REG: a weak password is refused")
    public void verifyWeakPassword() {
        String u = TestData.username("reg");
        RegisterPage page = new RegisterPage(driver).openPage();
        page.fill("Youel Tester", TestData.email(u), TestData.mobile(), u, "abc");
        page.submit();
        Assert.assertFalse(page.fieldError("password").isEmpty());
    }
}
