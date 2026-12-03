package tests.asmaa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.BudgetPage;
import pages.GoalsPage;
import pages.HomePage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

import java.util.Map;

/** Module: Budget and savings goals (Asmaa). */
public class BudgetAndGoalsTest extends BaseTest {

    @Test(priority = 1, description = "BUD: setting a budget shows it on the home card")
    public void verifySetBudget() {
        loginAs(Api.newCustomer("bud"), TestData.PASSWORD);
        new BudgetPage(driver).openPage().setBudget("4000");
        HomePage home = new HomePage(driver);
        home.open("/");
        Assert.assertTrue(home.budgetCardText().contains("4,000"), "Home should show the 4,000 budget");
    }

    @Test(priority = 2, description = "BUD: the save button on the budget page says Save budget (not Save expense)")
    public void verifyBudgetButtonText() {
        loginAs(Api.newCustomer("bud"), TestData.PASSWORD);
        Assert.assertEquals(new BudgetPage(driver).openPage().saveButtonText(), "Save budget");
    }

    @Test(priority = 3, description = "GOL: create a savings goal")
    public void verifyCreateGoal() {
        String user = Api.newCustomer("gol");
        Api.openAccount(Api.login(user, TestData.PASSWORD), "SAVINGS", "5000");
        loginAs(user, TestData.PASSWORD);
        GoalsPage goals = new GoalsPage(driver).openPage();
        goals.createGoal("Laptop QA", "10000");
        Assert.assertTrue(goals.hasGoal("Laptop QA"));
    }

    @Test(priority = 4, description = "GOL: adding money to a goal takes exactly that amount from the account (no interest)")
    public void verifyAddMoneyToGoal() {
        String user = Api.newCustomer("gol");
        String token = Api.login(user, TestData.PASSWORD);
        Map<String, Object> acc = Api.openAccount(token, "SAVINGS", "5000");
        long id = ((Number) acc.get("id")).longValue();
        loginAs(user, TestData.PASSWORD);
        GoalsPage goals = new GoalsPage(driver).openPage();
        goals.createGoal("Trip QA", "3000");
        goals.addMoney("Trip QA", "1000");
        goals.isDisplayed(GoalsPage.TOAST);
        Assert.assertEquals(Api.balance(token, id), 4000.0, 0.001, "Account balance should drop by 1,000");
        Assert.assertTrue(goals.goalText("Trip QA").contains("33%"), "Goal should show 33%");
    }
}
