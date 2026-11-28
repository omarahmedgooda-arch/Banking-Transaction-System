package com.ershak.qa.tests;

import com.ershak.qa.utils.Api;
import com.ershak.qa.utils.Config;
import com.ershak.qa.utils.Db;
import com.ershak.qa.utils.TestData;
import io.restassured.response.Response;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Map;

/** API + DB examples (Omar Mostafa / Mohamed Hany style). Runs locally. */
public class ApiSmokeTest {

    @Test(description = "API: deposit raises the balance; DB agrees")
    public void depositUpdatesBalance() {
        String u = Api.registerCustomer("api");
        String token = Api.login(u, TestData.STRONG_PASSWORD);
        long id = Api.openAccount(token, "CURRENT", "1000");
        Response r = Api.post(token, "/api/transactions/deposit", Map.of("accountId", id, "amount", "500"));
        Assert.assertEquals(r.statusCode(), 200, r.asString());
        if (!Config.isLive()) Assert.assertEquals(Db.value("SELECT balance FROM accounts WHERE id = ?", id), "1500.00");
    }

    @Test(description = "API: 5,000 to a new recipient asks for OTP; the code comes from /api/sms")
    public void otpFlow() {
        String sender = Api.login(Api.registerCustomer("otp"), TestData.STRONG_PASSWORD);
        long from = Api.openAccount(sender, "CURRENT", "30000");
        String receiverToken = Api.login(Api.registerCustomer("rcv"), TestData.STRONG_PASSWORD);
        Api.openAccount(receiverToken, "CURRENT", "100");
        String toNumber = Api.get(receiverToken, "/api/accounts").jsonPath().getString("[0].accountNumber");

        Response t = Api.post(sender, "/api/transactions/transfer",
                Map.of("fromAccountId", from, "toAccountNumber", toNumber, "amount", "5000"));
        Assert.assertEquals(t.jsonPath().getString("transaction.status"), "PENDING_OTP", t.asString());
        long txId = t.jsonPath().getLong("transaction.id");

        Response ok = Api.post(sender, "/api/transactions/" + txId + "/otp", Map.of("code", Api.latestOtp(sender)));
        Assert.assertTrue(ok.jsonPath().getBoolean("success"), ok.asString());
    }

    @Test(description = "API: admin endpoint with a customer token is refused")
    public void customerCannotUseAdmin() {
        String token = Api.login(Api.registerCustomer("sec"), TestData.STRONG_PASSWORD);
        Assert.assertEquals(Api.get(token, "/api/admin/customers").statusCode(), 403);
    }
}
