package com.ershak.qa.tests;

import com.ershak.qa.base.BaseTest;
import com.ershak.qa.pages.LoginPage;
import com.ershak.qa.utils.Api;
import com.ershak.qa.utils.Config;
import com.ershak.qa.utils.TestData;
import org.testng.Assert;
import org.testng.annotations.Test;

/** Examples for Omar Ahmed's LOG section. Lockout uses a fresh user so nobody's account gets locked. */
public class LoginTest extends BaseTest {

    @Test(description = "LOG-01 Customer login opens Home")
    public void customerLogin() {
        String u = Api.registerCustomer("log");
        new LoginPage(driver).loginAs(u, TestData.STRONG_PASSWORD);
        Assert.assertTrue(new LoginPage(driver).pageContains("Add expense"), "Home with the (+) button should open");
    }

    @Test(description = "LOG-05 Wrong password shows tries left")
    public void wrongPasswordShowsTriesLeft() {
        String u = Api.registerCustomer("log");
        LoginPage p = new LoginPage(driver).loginAs(u, "Wrong1234");
        Assert.assertTrue(p.alertText().contains("2 tries left"), p.alertText());
    }

    @Test(description = "LOG-04 Unknown username gets the generic message")
    public void unknownUser() {
        LoginPage p = new LoginPage(driver).loginAs("nobody." + TestData.stamp(), "Whatever1");
        Assert.assertEquals(p.alertText().trim(), "Wrong username or password.");
    }

    @Test(description = "LOG-06 Third wrong password locks the login")
    public void thirdWrongLocks() {
        if (Config.isLive()) throw new org.testng.SkipException("Lockout runs locally only");
        String u = Api.registerCustomer("lock");
        LoginPage p = new LoginPage(driver);
        for (int i = 0; i < 3; i++) p.loginAs(u, "Wrong1234");
        Assert.assertTrue(p.alertText().contains("locked"), p.alertText());
    }
}
