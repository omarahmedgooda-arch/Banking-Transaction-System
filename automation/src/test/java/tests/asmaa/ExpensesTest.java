package tests.asmaa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.ExpensesPage;
import pages.HomePage;
import pages.QuickAddPage;
import tests.BaseTest;
import utils.Api;
import utils.Setup;
import utils.TestData;

import java.util.Map;

/** Asmaa - Expenses (automates TC-COACH-01, 02, 03). */
public class ExpensesTest extends BaseTest {

    private double spent(String token) {
        Map<String, Object> o = Api.get(token, "/api/coach/overview").map();
        return Double.parseDouble(String.valueOf(o.get("spent")));
    }

    @Test(description = "AUTO-COACH-01 | TC-COACH-01 | Verify that a customer can add an expense")
    public void verifyCustomerCanAddExpense() {
        Setup.Customer c = Setup.customer("exp", "CURRENT", "1000", false);
        loginAs(c.username(), TestData.PASSWORD);
        QuickAddPage add = new HomePage(driver).openQuickAdd();
        add.amount("120").category("Groceries").note("خضار").save();
        add.isDisplayed(QuickAddPage.TOAST);
        Assert.assertTrue(new ExpensesPage(driver).openPage().hasExpense("خضار"), "Expense should be listed");
        Assert.assertEquals(spent(c.token()), 120.0, 0.001);
    }

    @Test(description = "AUTO-COACH-02 | TC-COACH-02 | Verify the allowed expense amounts")
    public void verifyAllowedExpenseAmounts() {
        Setup.Customer c = Setup.customer("amt", "CURRENT", "1000", false);
        for (String bad : new String[] {"0", "-5", "1000001"}) {
            Api.Res r = Api.post(c.token(), "/api/coach/expenses", Map.of("categoryId", 3, "amount", bad, "source", "MANUAL"));
            Assert.assertEquals(r.status(), 400, bad + " should be refused");
        }
        loginAs(c.username(), TestData.PASSWORD);
        QuickAddPage add = new HomePage(driver).openQuickAdd();
        add.amount("1000000").category("Groceries").save();
        add.isDisplayed(QuickAddPage.TOAST);
        Assert.assertEquals(spent(c.token()), 1000000.0, 0.001, "1,000,000 is allowed");
        Api.Res small = Api.post(c.token(), "/api/coach/expenses", Map.of("categoryId", 3, "amount", "0.01", "source", "MANUAL"));
        Assert.assertEquals(small.status(), 201, "0.01 is allowed");
    }

    @Test(description = "AUTO-COACH-03 | TC-COACH-03 | Verify that an expense can be edited and deleted")
    public void verifyExpenseCanBeEditedAndDeleted() {
        Setup.Customer c = Setup.customer("edt", "CURRENT", "1000", false);
        Api.post(c.token(), "/api/coach/expenses", Map.of("categoryId", 3, "amount", "120", "note", "Edit me", "source", "MANUAL"));
        loginAs(c.username(), TestData.PASSWORD);
        ExpensesPage list = new ExpensesPage(driver).openPage();
        list.openExpense("Edit me");
        // Opening an expense shows the Edit sheet with the amount ready to change.
        list.type(org.openqa.selenium.By.id("eamt"), "150");
        list.myClick(ExpensesPage.button("Save expense"));
        list.wait.until(d -> spent(c.token()) == 150.0);
        Assert.assertEquals(spent(c.token()), 150.0, 0.001, "Total follows the edit");

        list.openExpense("Edit me");
        list.myClick(ExpensesPage.button("Delete"));
        list.myClick(ExpensesPage.button("Yes"));
        list.wait.until(d -> spent(c.token()) == 0.0);
        Assert.assertEquals(spent(c.token()), 0.0, 0.001, "Total goes back after delete");
        Assert.assertTrue(Api.get(c.token(), "/api/coach/expenses").list().isEmpty(), "The expense is gone");
    }
}
