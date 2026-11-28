package com.ershak.qa.tests;

import com.ershak.qa.base.BaseTest;
import com.ershak.qa.pages.LoginPage;
import com.ershak.qa.pages.QuickAddPage;
import com.ershak.qa.utils.Api;
import com.ershak.qa.utils.Config;
import com.ershak.qa.utils.Db;
import com.ershak.qa.utils.TestData;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Map;

/** Example for Youel's QAD section + DB-04. */
public class QuickAddTest extends BaseTest {

    @Test(description = "QAD-01 + DB-04 Log 85 Groceries and find it in the database")
    public void logExpense() {
        String u = Api.registerCustomer("qad");
        new LoginPage(driver).loginAs(u, TestData.STRONG_PASSWORD);
        QuickAddPage q = new QuickAddPage(driver).open();
        q.amount("85").category("Groceries").save();
        Assert.assertTrue(q.pageContains("Saved"), "Saved toast");

        if (Config.isLive()) return;
        Map<String, Object> row = Db.row(
                "SELECT e.amount, e.source FROM expenses e JOIN users u ON u.id = e.user_id WHERE u.username = ? ORDER BY e.id DESC", u);
        Assert.assertEquals(row.get("amount"), "85.00");
        Assert.assertEquals(row.get("source"), "MANUAL");
    }
}
