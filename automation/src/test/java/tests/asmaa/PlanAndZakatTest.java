package tests.asmaa;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.HomePage;
import pages.PlanPage;
import pages.ZakatPage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: Monthly plan and zakat (Asmaa). */
public class PlanAndZakatTest extends BaseTest {

    @Test(priority = 1, description = "PLN: the monthly plan uses my income and real spending, and can be downloaded")
    public void verifyMonthlyPlan() {
        loginAs(Api.newCustomer("pln"), TestData.PASSWORD);
        new HomePage(driver).openQuickAdd().amount("900").category("Groceries").save();
        new HomePage(driver).openQuickAdd().amount("400").category("Outings").save();
        PlanPage plan = new PlanPage(driver).openPage();
        plan.setIncome("10000");
        Assert.assertTrue(plan.headline().contains("%"), "Headline should show the saving percentage");
        Assert.assertTrue(plan.categoryRows() >= 2, "Both categories should be in the table");
        Assert.assertTrue(plan.stepsCount() >= 3, "The plan should give at least 3 steps");
        Assert.assertTrue(plan.pdfButtonShown());
    }

    @Test(priority = 2, description = "ZAK: savings below the nisab owe no zakat")
    public void verifyZakatBelowNisab() {
        loginAs(Api.newCustomer("zak"), TestData.PASSWORD);
        ZakatPage z = new ZakatPage(driver).openPage();
        z.fill("100000", "4000"); // nisab = 85 x 4000 = 340,000
        Assert.assertTrue(z.resultText().toLowerCase().contains("no zakat") || z.resultText().contains("below"),
                "Below the nisab the page should say (in English) that no zakat is due");
    }

    @Test(priority = 3, description = "ZAK: savings above the nisab owe 2.5%")
    public void verifyZakatAboveNisab() {
        loginAs(Api.newCustomer("zak"), TestData.PASSWORD);
        ZakatPage z = new ZakatPage(driver).openPage();
        z.fill("400000", "4000");
        Assert.assertTrue(z.resultText().contains("10,000"), "2.5% of 400,000 = 10,000");
    }
}
