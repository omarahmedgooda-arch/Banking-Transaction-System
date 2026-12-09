package tests.asmaa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.BudgetPage;
import pages.GoalsPage;
import pages.HomePage;
import pages.NotificationsPage;
import tests.BaseTest;
import utils.Api;
import utils.Setup;
import utils.TestData;

import java.time.YearMonth;
import java.util.Map;

/** Asmaa - Budget and goals (automates TC-COACH-09, 11, 14). */
public class BudgetAndGoalsTest extends BaseTest {

    @Test(description = "AUTO-COACH-04 | TC-COACH-09 | Verify that the monthly budget can be saved")
    public void verifyMonthlyBudgetCanBeSaved() {
        Setup.Customer c = Setup.customer("bud", "CURRENT", "1000", false);
        loginAs(c.username(), TestData.PASSWORD);
        new BudgetPage(driver).openPage().setBudget("8000");
        HomePage home = new HomePage(driver);
        home.open("/");
        String card = home.wait.until(d -> {
            String text = home.budgetCardText();
            return text.replace(",", "").contains("8000") ? text : null;
        });
        Assert.assertTrue(card.replace(",", "").contains("8000"), "The budget ring should use 8,000");
    }

    @Test(description = "AUTO-COACH-05 | TC-COACH-11 | Verify the low budget alert")
    public void verifyLowBudgetAlert() {
        Setup.Customer c = Setup.customer("lowb", "CURRENT", "1000", false);
        Api.call("PUT", c.token(), "/api/coach/budget", Map.of("month", YearMonth.now().toString(), "amount", "5000"));
        Api.post(c.token(), "/api/coach/expenses", Map.of("categoryId", 3, "amount", "4300", "source", "MANUAL"));
        Api.post(c.token(), "/api/coach/expenses", Map.of("categoryId", 3, "amount", "400", "source", "MANUAL"));
        loginAs(c.username(), TestData.PASSWORD);
        Assert.assertTrue(new NotificationsPage(driver).openPage().has("Ershein: Only 10% left"), "Low budget notification should appear");
    }

    @Test(description = "AUTO-COACH-06 | TC-COACH-14 | Verify that money can be added to and taken from a goal")
    public void verifyMoneyCanBeAddedAndTakenFromGoal() {
        Setup.Customer c = Setup.customer("goal", "SAVINGS", "5000", false);
        Api.post(c.token(), "/api/goals", Map.of("accountId", c.accountId(), "name", "Summer trip", "targetAmount", "20000"));
        loginAs(c.username(), TestData.PASSWORD);
        GoalsPage goals = new GoalsPage(driver).openPage();
        goals.addMoney("Summer trip", "500");
        goals.isDisplayed(GoalsPage.TOAST);
        goals.myClick(org.openqa.selenium.By.xpath("(//main//*[contains(@class,'card')][.//*[normalize-space(.)='Summer trip']]//button[normalize-space(.)='Move to account'])[1]"));
        goals.type(org.openqa.selenium.By.id("gamount"), "200");
        goals.myClick(org.openqa.selenium.By.xpath("//*[contains(@class,'sheet')]//button[contains(@class,'primary')]"));
        if (goals.isPresent(GoalsPage.button("Yes, move it"))) {
            goals.myClick(GoalsPage.button("Yes, move it"));
        }
        goals.isDisplayed(GoalsPage.TOAST);
        Map<String, Object> g = Api.get(c.token(), "/api/goals").list().get(0);
        Assert.assertEquals(Double.parseDouble(String.valueOf(g.get("savedAmount"))), 300.0, 0.001, "Goal has 300 more");
        Assert.assertEquals(Setup.balance(c), 4700.0, 0.001, "Savings has 300 less");
    }
}
