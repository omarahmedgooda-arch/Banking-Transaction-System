package tests.youel;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.ChatPage;
import pages.ProfilePage;
import pages.SecurityPage;
import pages.SettingsPage;
import tests.BaseTest;
import utils.Setup;
import utils.TestData;

/** Youel - Chat and profile (automates TC-AI-06, 08, 09). */
public class ProfileAndChatTest extends BaseTest {

    @Test(description = "AUTO-AI-01 | TC-AI-06 | Verify that the chat still answers when AI is not available")
    public void verifyChatAnswersWithoutAi() {
        Setup.Customer c = Setup.customer("chat", "CURRENT", "1000", false);
        loginAs(c.username(), TestData.PASSWORD);
        String reply = new ChatPage(driver).openPage().send("صرفت كام الشهر ده؟");
        Assert.assertFalse(reply.isBlank(), "A built-in reply should appear");
        Assert.assertFalse(reply.contains("حصلت مشكلة"), "No error reply");
    }

    @Test(description = "AUTO-AI-02 | TC-AI-08 | Verify the profile and login security details")
    public void verifyProfileAndLoginSecurity() {
        Setup.Customer c = Setup.customer("prof", "CURRENT", "1000", true);
        loginAs(c.username(), TestData.PASSWORD);
        ProfilePage profile = new ProfilePage(driver).openPage();
        String page = profile.getText(org.openqa.selenium.By.cssSelector("main"));
        Assert.assertTrue(page.contains("@" + c.username()), "Username shows");
        Assert.assertTrue(page.contains("Current account"), "Account shows");
        Assert.assertEquals(profile.pinStatus(), "Set");
        SecurityPage security = new SecurityPage(driver).openPage();
        Assert.assertTrue(security.hasSection("totp") && security.hasSection("devices") && security.hasSection("passkeys"));
    }

    @Test(description = "AUTO-AI-03 | TC-AI-09 | Verify that the language and theme choice is remembered")
    public void verifyLanguageAndThemeAreRemembered() {
        Setup.Customer c = Setup.customer("lang", null, null, false);
        loginAs(c.username(), TestData.PASSWORD);
        SettingsPage settings = new SettingsPage(driver).openPage();
        settings.arabic();
        driver.navigate().refresh();
        settings.wait.until(d -> "rtl".equals(settings.pageDirection()));
        Assert.assertEquals(settings.pageLanguage(), "ar");
        settings.myClick(org.openqa.selenium.By.xpath("//button[normalize-space(.)='English']"));
        settings.myClick(org.openqa.selenium.By.xpath("//button[normalize-space(.)='Dark']"));
        driver.navigate().refresh();
        settings.wait.until(d -> "ltr".equals(settings.pageDirection()));
        Assert.assertEquals(settings.pageLanguage(), "en");
        String theme = String.valueOf(js("return document.documentElement.dataset.theme || document.documentElement.className"));
        Assert.assertTrue(theme.contains("dark"), "Dark theme kept, got: " + theme);
    }
}
