package tests.asmaa;

import org.openqa.selenium.By;
import org.testng.Assert;
import org.testng.annotations.Test;
import pages.BasePage;
import tests.BaseTest;
import utils.Api;
import utils.TestData;

/** Module: Commitments — gam'eya, debts, bill split (Asmaa). */
public class CommitmentsTest extends BaseTest {

    private BasePage page() {
        return new BasePage(driver);
    }

    @Test(priority = 1, description = "LIF: a gam'eya shows the pot and the month I receive it")
    public void verifyGameya() {
        loginAs(Api.newCustomer("gam"), TestData.PASSWORD);
        BasePage p = page();
        p.open("/life");
        p.myClick(By.xpath("//*[@data-testid='gameyas']/button[contains(@class,'primary')]"));
        p.type(By.id("gm-name"), "Work QA");
        p.type(By.id("gm-monthly"), "1000");
        p.type(By.id("gm-members"), "10");
        p.type(By.id("gm-turn"), "3");
        p.myClick(By.cssSelector(".sheet button.btn.primary"));
        String card = p.getText(By.xpath("//*[@data-testid='gameyas']//div[contains(@class,'card')][.//*[contains(.,'Work QA')]]"));
        Assert.assertTrue(card.contains("10,000.00"), "Pot = 1,000 x 10");
    }

    @Test(priority = 2, description = "LIF: a debt I owe is totalled and can be paid in parts (no interest)")
    public void verifyDebtPartPayment() {
        String user = Api.newCustomer("dbt");
        String token = Api.login(user, TestData.PASSWORD);
        Api.post(token, "/api/life/debts", java.util.Map.of("direction", "I_OWE", "person", "Ahmed", "amount", "600"));
        loginAs(user, TestData.PASSWORD);
        BasePage p = page();
        p.open("/life?tab=debts");
        Assert.assertTrue(p.getText(By.cssSelector("[data-testid='debts']")).contains("600.00"));
        Api.Res d = Api.get(token, "/api/life/debts");
        long id = ((Number) d.list().get(0).get("id")).longValue();
        Api.post(token, "/api/life/debts/" + id + "/pay", java.util.Map.of("amount", "200"));
        Assert.assertEquals(Double.parseDouble(String.valueOf(Api.get(token, "/api/life/debts").list().get(0).get("left"))), 400.0, 0.001,
                "600 - 200 = 400, no interest added");
    }

    @Test(priority = 3, description = "LIF: splitting a 900 bill with 2 friends (including me) = 300 each, and the Ershak friend gets a request")
    public void verifySplitBill() {
        String friend = Api.newCustomer("frn");
        String user = Api.newCustomer("spl");
        loginAs(user, TestData.PASSWORD);
        BasePage p = page();
        p.open("/life?tab=split");
        p.type(By.id("split-title"), "Dinner QA");
        p.type(By.id("split-total"), "900");
        p.type(By.cssSelector("[data-testid='splits'] input[placeholder='Name']"), "Sara");
        p.myClick(By.xpath("//*[@data-testid='splits']//button[contains(.,'Add person')]"));
        p.type(By.xpath("(//*[@data-testid='splits']//input[@placeholder='Name'])[2]"), "Friend");
        p.type(By.xpath("(//*[@data-testid='splits']//input[@dir='ltr'])[2]"), friend);
        Assert.assertTrue(p.getText(By.cssSelector("[data-testid='splits'] form")).contains("300.00"));
        p.myClick(By.cssSelector("[data-testid='splits'] form button.btn.primary"));
        p.isDisplayed(BasePage.TOAST);
        String ft = Api.login(friend, TestData.PASSWORD);
        Assert.assertTrue(Api.get(ft, "/api/notifications").body().contains("Dinner QA"), "Friend should get the request");
    }
}
