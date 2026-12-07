package xyz.digitalbank.demo.Activity;

import java.net.URL;
import java.time.Duration;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.remote.DesiredCapabilities;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import io.appium.java_client.android.AndroidDriver;
import com.perfecto.reportium.client.ReportiumClient;

public class testlogin {
    WebDriver driver;
    ReportiumClient reportiumClient;

    @Test
    public void appiumTest() throws Exception {
        // Fetch security token safely from Environment Variable or System Property
        String securityToken = System.getenv("PERFECTO_SECURITY_TOKEN");
        if (securityToken == null || securityToken.isEmpty()) {
            securityToken = System.getProperty("PERFECTO_SECURITY_TOKEN");
        }

        if (securityToken == null || securityToken.isEmpty()) {
            throw new IllegalArgumentException("Security token is missing! Pass PERFECTO_SECURITY_TOKEN as an environment variable or system property.");
        }

        String cloudName = "demo";
        String repositoryKey = "PUBLIC:Digital-Bank-1.4.apk";

        // Set capabilities
        DesiredCapabilities capabilities = new DesiredCapabilities();
        capabilities.setCapability("platformName", "Android");
        capabilities.setCapability("model", "Google Pixel 6");
        capabilities.setCapability("enableAppiumBehavior", true);
        capabilities.setCapability("openDeviceTimeout", 2);
        capabilities.setCapability("app", repositoryKey);
        capabilities.setCapability("appPackage", "xyz.digitalbank.demo");
        capabilities.setCapability("autoLaunch", true);
        capabilities.setCapability("takesScreenshot", false);
        capabilities.setCapability("screenshotOnError", true);
        capabilities.setCapability("securityToken", securityToken);

        // Initialize Appium Driver
        URL cloudUrl = new URL("https://" + cloudName + ".perfectomobile.com/nexperience/perfectomobile/wd/hub");
        driver = new AndroidDriver(cloudUrl, capabilities);

        // Use Duration instead of deprecated TimeUnit
        driver.manage().timeouts().implicitlyWait(Duration.ofSeconds(15));

        // Test Steps
        driver.findElement(By.id("emailInput")).sendKeys("jsmith@demo.io");

        WebDriverWait wait30 = new WebDriverWait(driver, Duration.ofSeconds(30));
        WebDriverWait wait10 = new WebDriverWait(driver, Duration.ofSeconds(10));

        wait30.until(ExpectedConditions.presenceOfElementLocated(By.id("passwordInput"))).sendKeys("Demo123!");
        wait30.until(ExpectedConditions.presenceOfElementLocated(By.id("loginButton"))).click();

        By bankRecordXpath = By.xpath("//*[@text='500.0' and (preceding-sibling::* or following-sibling::*)[@text='1933.72']]");
        wait10.until(ExpectedConditions.presenceOfElementLocated(bankRecordXpath)).click();

        wait10.until(ExpectedConditions.presenceOfElementLocated(By.id("checkbox1"))).click();
        driver.findElement(By.id("getLocationButton")).click();
        driver.findElement(By.id("logoutButton")).click();
    }

    @AfterMethod
    public void afterMethod(ITestResult result) {
        if (driver != null) {
            driver.quit();
        }
    }
}