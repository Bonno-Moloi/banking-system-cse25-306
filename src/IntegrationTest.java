import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Short integration test: follows one user through the whole system
// (controller -> core model -> JDBC -> database) and checks the result in the
// model AND directly in the database. It uses a temporary in-memory database.
public class IntegrationTest {

    private static int passed = 0;
    private static int failed = 0;
    private static DatabaseManager db;

    public static void main(String[] args) {

        String url = "jdbc:h2:mem:integration;DB_CLOSE_DELAY=-1";
        db = new DatabaseManager(url);
        System.out.println("===== INTEGRATION TEST: BANKING SYSTEM =====\n");

        // Start the application (same wiring as BankingApp)
        AppSetup setup = new AppSetup(url);
        Bank bank = setup.loadBank();
        LoginController login = new LoginController(bank);
        RegistrationController register = new RegistrationController(bank, setup.getCustomerDAO(), setup.getAccountDAO());
        AccountController accounts = new AccountController(bank, login, setup.getAccountDAO(), setup.getTransactionDAO());

        check("IT-01", "Start-up saves the demo customer in the database", "1 customer, 3 accounts",
                count("SELECT COUNT(*) FROM customers", null) + " customer, "
                        + count("SELECT COUNT(*) FROM accounts", null) + " accounts");

        ActionResult wrong = login.login("john", "wrong");
        check("IT-02", "Login with a wrong password is refused", "false", "" + wrong.isOk());

        ActionResult right = login.login("john", "pass123");
        check("IT-03", "Login with the correct password works and the dashboard shows 3 accounts", "true, 3 accounts",
                right.isOk() + ", " + accounts.getAccountSummaries().size() + " accounts");

        String savings = accounts.getAccountNumberAt(0);
        String investment = accounts.getAccountNumberAt(1);
        String cheque = accounts.getAccountNumberAt(2);

        ActionResult dep = accounts.deposit(savings, "500");
        check("IT-04", "Deposit BWP500 into Savings reaches the database (balance and transaction)",
                "true, BWP2500.00, 2 transactions",
                dep.isOk() + ", " + money(dbBalance(savings)) + ", " + transactions(savings) + " transactions");

        ActionResult wd = accounts.withdraw(cheque, "300");
        check("IT-05", "Withdraw BWP300 from Cheque reaches the database", "true, BWP4700.00, 2 transactions",
                wd.isOk() + ", " + money(dbBalance(cheque)) + ", " + transactions(cheque) + " transactions");

        ActionResult blocked = accounts.withdraw(savings, "100");
        check("IT-06", "Withdrawal from Savings is refused and the database is unchanged", "false, BWP2500.00, 2 transactions",
                blocked.isOk() + ", " + money(dbBalance(savings)) + ", " + transactions(savings) + " transactions");

        accounts.addInterest(investment);
        login.logout();

        ActionResult reg = register.registerIndividual("Amy", "Tau", "Plot 7, Gaborone", "amy", "secret", "800");
        check("IT-07", "Registering a customer saves the customer and 2 accounts", "true, 2 customers, 2 accounts for Amy",
                reg.isOk() + ", " + count("SELECT COUNT(*) FROM customers", null) + " customers, "
                        + count("SELECT COUNT(*) FROM accounts WHERE customer_id = (SELECT customer_id FROM customers WHERE username = ?)", "amy")
                        + " accounts for Amy");

        ActionResult low = register.registerIndividual("Bob", "Kay", "Plot 8", "bob", "pw", "200");
        check("IT-08", "Opening deposit below BWP500 is refused and nothing is saved", "false, 2 customers",
                low.isOk() + ", " + count("SELECT COUNT(*) FROM customers", null) + " customers");

        // Restart the application: a new Bank and new controllers loaded from the database
        System.out.println("\n--- Restarting the application (data is loaded back from the database) ---\n");
        AppSetup setup2 = new AppSetup(url);
        Bank bank2 = setup2.loadBank();
        LoginController login2 = new LoginController(bank2);
        AccountController accounts2 = new AccountController(bank2, login2, setup2.getAccountDAO(), setup2.getTransactionDAO());

        login2.login("john", "pass123");
        check("IT-09", "After the restart John's balances and transactions are restored",
                "BWP2500.00, BWP1050.00, BWP4700.00, 2 Savings transactions",
                balanceOf(accounts2.getAccountSummaries().get(0)) + ", "
                        + balanceOf(accounts2.getAccountSummaries().get(1)) + ", "
                        + balanceOf(accounts2.getAccountSummaries().get(2)) + ", "
                        + accounts2.getTransactionLines(accounts2.getAccountNumberAt(0)).size() + " Savings transactions");
        login2.logout();

        ActionResult amy = login2.login("amy", "secret");
        check("IT-10", "After the restart the customer registered earlier can log in", "true", "" + amy.isOk());

        System.out.println("\n===== SUMMARY =====");
        System.out.println("Tests run: " + (passed + failed) + "   Passed: " + passed + "   Failed: " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String id, String what, String expected, String actual) {
        boolean ok = expected.equals(actual);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.println(id + " | " + what + " | Expected: " + expected + " | Actual: " + actual
                + " | " + (ok ? "PASS" : "FAIL"));
    }

    // ----- Direct database queries (they do not use the DAO classes) -----

    private static int count(String sql, String parameter) {
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            if (parameter != null) {
                ps.setString(1, parameter);
            }
            ResultSet rs = ps.executeQuery();
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private static double dbBalance(String accountNumber) {
        try (Connection con = db.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT balance FROM accounts WHERE account_number = ?")) {
            ps.setString(1, accountNumber);
            ResultSet rs = ps.executeQuery();
            rs.next();
            return rs.getDouble(1);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private static int transactions(String accountNumber) {
        return count("SELECT COUNT(*) FROM transactions WHERE account_number = ?", accountNumber);
    }

    private static String money(double amount) {
        return "BWP" + String.format("%.2f", amount);
    }

    // "Savings | S1001 | Status: Active | Balance: BWP2500.00" -> "BWP2500.00"
    private static String balanceOf(String summary) {
        return summary.substring(summary.indexOf("Balance: ") + 9);
    }
}
