# FD mock lookup

This lookup returns fictional FD data without calling CBS. It is disabled by
default and is intended for isolated test environments only. Enable it with
`LOS_CBS_FD_TEST_LOOKUP_ENABLED=true`.

An authenticated LOS administrator can enter `FD-TEST-001` to retrieve the
fictional holder, ₹5,00,000 principal, 7% interest rate and 2028-12-31 maturity.
Other IDs return not found. No LOS-to-CBS customer mapping is required.

The response explicitly reports unverified ownership, unknown lien status and
`verifiedForLending: false`. With the test setting enabled, a complete
application using the unchanged sample FD details may be submitted as a test.
Other application inputs, such as utilized amount, remain editable. The server
checks drawing power and records `TEST_MOCK_UNVERIFIED`; it does not mark a
lien or verify an FD. Test applications cannot enter approval review. Live CBS
integration and real FD submission remain separate work.
