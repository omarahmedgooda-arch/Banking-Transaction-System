package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The customer home ("Ershein" coach home). */
public class HomePage extends BasePage {

    public HomePage(WebDriver driver) {
        super(driver);
    }

    private final By greetingName = By.cssSelector("main.page > .between p:nth-of-type(2), main.page > .between div > p:last-child");
    private final By budgetCard = By.cssSelector("[data-tour='budget']");
    private final By fab = By.cssSelector("button.fab");
    private final By tourBtn = By.cssSelector("[data-testid='tour-btn']");
    private final By tour = By.cssSelector("[data-testid='tour']");
    private final By tourNext = By.cssSelector("[data-testid='tour-next']");
    private final By quickActions = By.cssSelector("[data-tour='actions'] a.qa");
    private final By bell = By.cssSelector("button[aria-label^='Notifications']");

    public boolean isLoaded() {
        return isDisplayed(budgetCard);
    }

    public String budgetCardText() {
        return getText(budgetCard);
    }

    public QuickAddPage openQuickAdd() {
        myClick(fab);
        return new QuickAddPage(driver);
    }

    public void startTour() {
        myClick(tourBtn);
        isDisplayed(tour);
    }

    public boolean tourVisible() {
        return isPresent(tour);
    }

    public String tourTitle() {
        return getText(By.cssSelector(".tour-tip h3"));
    }

    public void tourNext() {
        myClick(tourNext);
    }

    public int quickActionCount() {
        isDisplayed(quickActions);
        return all(quickActions).size();
    }

    public void openQuickAction(String label) {
        myClick(By.xpath("//nav[@data-tour='actions']//a[normalize-space(.)='" + label + "']"));
    }

    public void openNotifications() {
        myClick(bell);
    }

    public void goToTab(String label) {
        myClick(By.xpath("//nav[contains(@class,'tabbar')]//a[normalize-space(.)='" + label + "']"));
    }
}
