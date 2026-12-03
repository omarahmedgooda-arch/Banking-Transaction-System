package tests.youel;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.ExpensesPage;
import pages.HomePage;
import pages.QuickAddPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: Quick add, expenses list and home (Youel). */
public class ExpensesTest extends BaseTest {

    @Test(priority = 1, description = "QAD: log an expense from (+) and see it in the list")
    public void verifyQuickAddExpense() {
        loginAs(Api.newCustomer("qad"), TestData.PASSWORD);
        QuickAddPage add = new HomePage(driver).openQuickAdd();
        add.amount("85").category("Groceries").note("Bread QA").save();
        ExpensesPage list = new ExpensesPage(driver).openPage();
        Assert.assertTrue(list.hasExpense("Bread QA"), "The new expense should be in the list");
    }

    @Test(priority = 2, description = "QAD: saving without an amount is refused")
    public void verifyQuickAddNeedsAmount() {
        loginAs(Api.newCustomer("qad"), TestData.PASSWORD);
        QuickAddPage add = new HomePage(driver).openQuickAdd();
        add.category("Groceries").save();
        Assert.assertTrue(add.isOpen(), "The sheet should stay open");
        Assert.assertFalse(add.errorText().isEmpty(), "An error should explain what's missing");
    }

    @Test(priority = 3, description = "EXP: search finds an expense by its note")
    public void verifySearchExpenses() {
        loginAs(Api.newCustomer("exp"), TestData.PASSWORD);
        new HomePage(driver).openQuickAdd().amount("40").category("Groceries").note("Milk QA").save();
        new HomePage(driver).openQuickAdd().amount("60").category("Groceries").note("Juice QA").save();
        ExpensesPage list = new ExpensesPage(driver).openPage();
        list.search("Milk");
        Assert.assertTrue(list.hasExpense("Milk QA"));
        Assert.assertFalse(list.hasExpense("Juice QA"), "Search should hide other expenses");
    }

    @Test(priority = 4, description = "HOM: home shows the quick actions (Transfer, Accounts, My plan, Commitments)")
    public void verifyHomeQuickActions() {
        loginAs(Api.newCustomer("hom"), TestData.PASSWORD);
        HomePage home = new HomePage(driver);
        Assert.assertEquals(home.quickActionCount(), 4);
        home.openQuickAction("My plan");
        home.waitForUrl("/plan");
    }
}
