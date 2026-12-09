package tests.omarahmed;

import org.openqa.selenium.By;
import org.testng.Assert;
import org.testng.annotations.Test;
import pages.CreatePinPage;
import pages.RegisterPage;
import pages.SecondStepPage;
import tests.BaseTest;
import utils.TestData;

/** Omar Ahmed - Registration (automates TC-AUTH-01, 05, 07, 08). */
public class RegistrationTest extends BaseTest {

    @Test(description = "AUTO-AUTH-01 | TC-AUTH-01 | Verify that a new user can sign up with valid data")
    public void verifyNewUserCanSignUpWithValidData() {
        String user = TestData.username("new");
        RegisterPage register = new RegisterPage(driver).openPage();
        register.fill("Test User", user.replace('.', '_') + "@test.com", TestData.mobile(), user, "Strong123");
        register.submit();

        SecondStepPage code = new SecondStepPage(driver);
        Assert.assertTrue(code.isShown(), "The code screen should appear");
        Assert.assertTrue(driver.getPageSource().contains("*******@test.com"), "The email should be partly hidden");
        code.enterCode(code.testModeCode());

        CreatePinPage pin = new CreatePinPage(driver);
        Assert.assertTrue(pin.isShown(), "A new customer should choose a transfer PIN first");
        pin.create("Strong123", "482913", "482913");
        register.waitForUrl("/profile");
        Assert.assertTrue(register.isDisplayed(By.xpath("//*[normalize-space(.)='Open an account']")), "Open an account form should show");
    }

    @Test(description = "AUTO-AUTH-02 | TC-AUTH-05 | Verify that weak passwords are refused")
    public void verifyWeakPasswordsAreRefused() {
        String[][] cases = {{"short1A", "8+ characters"}, {"alllower123", "Upper case"}, {"ALLUPPER123", "Lower case"}, {"NoDigitsHere", "A number"}};
        for (String[] c : cases) {
            String user = TestData.username("weak");
            RegisterPage register = new RegisterPage(driver).openPage();
            register.fill("Test User", user.replace('.', '_') + "@test.com", TestData.mobile(), user, c[0]);
            By missingRule = By.xpath("//span[contains(@class,'badge')][not(contains(@class,'ok'))][normalize-space(.)='" + c[1] + "']");
            Assert.assertTrue(register.isPresent(missingRule), c[0] + ": '" + c[1] + "' should stay unchecked");
            register.submit();
            Assert.assertEquals(register.fieldError("password"), "Your password needs all four checks.", c[0]);
            Assert.assertTrue(driver.getCurrentUrl().endsWith("/register"), c[0] + ": no account should be created");
        }
    }

    @Test(description = "AUTO-AUTH-03 | TC-AUTH-07 | Verify that sign-up is refused for an email that is already used, even in capital letters")
    public void verifyUsedEmailInCapitalLettersIsRefused() {
        String user = TestData.username("dup");
        RegisterPage register = new RegisterPage(driver).openPage();
        register.fill("Test User", "DEMO@Example.com", TestData.mobile(), user, "Strong123");
        register.submit();
        Assert.assertEquals(register.errorText(), "An account with this email already exists.");
    }

    @Test(description = "AUTO-AUTH-04 | TC-AUTH-08 | Verify that sign-up is refused for a mobile number that is already used")
    public void verifyUsedMobileIsRefused() {
        String user = TestData.username("dup");
        RegisterPage register = new RegisterPage(driver).openPage();
        register.fill("Test User", user.replace('.', '_') + "@test.com", "01023339001", user, "Strong123");
        register.submit();
        Assert.assertEquals(register.errorText(), "An account with this phone number already exists.");
    }
}
