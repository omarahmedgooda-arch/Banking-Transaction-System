package tests.mohamedhany;

import org.testng.Assert;
import org.testng.annotations.Test;
import pages.LifePage;
import tests.BaseTest;
import utils.Api;
import utils.Setup;
import utils.TestData;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

/** Mohamed Hany - Gam'eya and debts (automates TC-LIFE-01, 02, 03, 04). */
public class LifeTest extends BaseTest {

    @Test(description = "AUTO-LIFE-01 | TC-LIFE-01 | Verify that a customer can add a gam'eya")
    public void verifyCustomerCanAddGameya() {
        Setup.Customer c = Setup.customer("gm", "CURRENT", "1000", false);
        loginAs(c.username(), TestData.PASSWORD);
        LifePage life = new LifePage(driver).openPage();
        life.addGameya("Work gameya", "1000", "10", "3", "5", "Om Ahmed");
        life.isDisplayed(LifePage.TOAST);
        Map<String, Object> g = Api.get(c.token(), "/api/life/gameyas").list().get(0);
        Assert.assertEquals(Double.parseDouble(String.valueOf(g.get("pot"))), 10000.0, 0.001, "Total 10,000");
        Assert.assertEquals(g.get("receiveMonth"), YearMonth.now().plusMonths(2).toString(), "Turn 3 = 3rd month");
        Assert.assertTrue(life.gameyaText("Work gameya").contains("10,000"), "Card shows the total");
    }

    @Test(description = "AUTO-LIFE-02 | TC-LIFE-02 | Verify that my turn cannot be more than the number of members")
    public void verifyTurnCannotBeMoreThanMembers() {
        Setup.Customer c = Setup.customer("gm2", "CURRENT", "1000", false);
        loginAs(c.username(), TestData.PASSWORD);
        LifePage life = new LifePage(driver).openPage();
        life.addGameya("Bad gameya", "1000", "5", "7", "5", "Om Ahmed");
        Assert.assertTrue(life.errorText().contains("Your turn must be between 1 and 5."), "Got: " + life.errorText());
        Assert.assertTrue(Api.get(c.token(), "/api/life/gameyas").list().isEmpty(), "Nothing saved");
    }

    @Test(description = "AUTO-LIFE-03 | TC-LIFE-03 | Verify that the gam'eya card shows the next payment and the month I receive")
    public void verifyGameyaCardShowsNextPaymentAndReceiveMonth() {
        Setup.Customer c = Setup.customer("gm3", "CURRENT", "1000", false);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Api.post(c.token(), "/api/life/gameyas", Map.of("name", "Office gameya", "monthly", "1000", "members", 10, "myTurn", 4,
                "startMonth", YearMonth.from(tomorrow).minusMonths(2).toString(), "payDay", tomorrow.getDayOfMonth(), "organizer", "Om Ahmed"));
        Map<String, Object> g = Api.get(c.token(), "/api/life/gameyas").list().get(0);
        Assert.assertEquals(g.get("nextPayment"), tomorrow.toString(), "Next payment is tomorrow");
        Assert.assertEquals(g.get("receiveMonth"), YearMonth.from(tomorrow).plusMonths(1).toString(), "Receive 3 months after the first");
        loginAs(c.username(), TestData.PASSWORD);
        String card = new LifePage(driver).openPage().gameyaText("Office gameya");
        Assert.assertTrue(card.contains("10,000"), "Total 10,000 on the card");
    }

    @Test(description = "AUTO-LIFE-04 | TC-LIFE-04 | Verify a partial debt payment")
    public void verifyPartialDebtPayment() {
        Setup.Customer c = Setup.customer("debt", "CURRENT", "1000", false);
        Api.post(c.token(), "/api/life/debts", Map.of("direction", "I_OWE", "person", "Khaled", "amount", "800",
                "dueDate", LocalDate.now().plusDays(10).toString(), "note", "loan"));
        loginAs(c.username(), TestData.PASSWORD);
        LifePage life = new LifePage(driver).openPage();
        life.tab("Debts");
        life.payDebt("Khaled", "300");
        life.wait.until(d -> Double.parseDouble(String.valueOf(Api.get(c.token(), "/api/life/debts").list().get(0).get("left"))) == 500.0);
        Assert.assertEquals(Double.parseDouble(String.valueOf(Api.get(c.token(), "/api/life/debts").list().get(0).get("left"))), 500.0, 0.001);
    }
}
