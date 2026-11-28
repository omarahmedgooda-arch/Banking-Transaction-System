package com.ershak.qa.tests;

import com.ershak.qa.base.BaseTest;
import com.ershak.qa.pages.RegisterPage;
import com.ershak.qa.utils.Config;
import com.ershak.qa.utils.Db;
import com.ershak.qa.utils.TestData;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Map;

/** Examples for Youel's REG section + a DB check (DB-01). */
public class RegistrationTest extends BaseTest {

    @Test(description = "REG-01 + DB-01 Register, then the password is stored hashed")
    public void registerAndCheckDb() {
        String u = TestData.username("reg");
        RegisterPage page = new RegisterPage(driver).open(Config.baseUrl());
        page.fill("Youel QA", TestData.email(u), TestData.mobile(), u, TestData.STRONG_PASSWORD).submit();
        Assert.assertTrue(page.pageContains("Youel QA"), "The new customer should be signed in");

        if (Config.isLive()) return; // database checks are local only
        Map<String, Object> row = Db.row("SELECT password_hash, salt, role FROM users WHERE username = ?", u);
        Assert.assertFalse(row.isEmpty(), "user row exists");
        Assert.assertNotEquals(row.get("password_hash"), TestData.STRONG_PASSWORD);
        Assert.assertNotNull(row.get("salt"));
        Assert.assertEquals(row.get("role"), "CUSTOMER");
    }

    @Test(description = "REG-06 Username already taken")
    public void usernameTaken() {
        RegisterPage page = new RegisterPage(driver).open(Config.baseUrl());
        page.fill("Dup User", TestData.email(TestData.username("dup")), TestData.mobile(), "youel", TestData.STRONG_PASSWORD).submit();
        Assert.assertTrue(page.alertText().contains("already taken"), page.alertText());
    }
}
