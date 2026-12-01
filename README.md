# Banking System - Core Model (Part A, Task 4)

Simple Java implementation of the core classes from the class diagram.
No GUI and no database.

## Classes
- `Account` (abstract) - accountNumber, balance, branch, deposit(), withdraw(), getBalance()
- `SavingsAccount` - 0.05% monthly interest, withdrawals blocked
- `InvestmentAccount` - 5% monthly interest, minimum opening balance BWP500
- `ChequeAccount` - can be linked to an employer
- `Customer` (abstract) - customerID, address, openAccount(), getAccounts()
- `Individual` and `Company` - extend Customer
- `Transaction` - records every deposit, withdrawal and interest
- `Main` - test program

## Run (in Codespaces terminal)
```
javac -d out src/*.java
java -cp out Main
```
