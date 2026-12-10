-- Company details printed on documents (delivery challan header): name, address, GSTIN, contacts and logo.
-- One row (company_id = 1), edited in Masters > Company. Safe to re-run.

CREATE TABLE IF NOT EXISTS trading_company_profile (
    company_id    INT          NOT NULL PRIMARY KEY,
    company_name  VARCHAR(200) NOT NULL,
    address1      VARCHAR(255) NULL,
    address2      VARCHAR(255) NULL,
    city          VARCHAR(100) NULL,
    state         VARCHAR(100) NULL,
    pincode       VARCHAR(10)  NULL,
    gst_no        VARCHAR(15)  NULL,
    pan_no        VARCHAR(10)  NULL,
    cin_no        VARCHAR(21)  NULL,
    phone         VARCHAR(50)  NULL,
    email         VARCHAR(150) NULL,
    website       VARCHAR(150) NULL,
    dc_note       VARCHAR(1000) NULL,
    logo          MEDIUMBLOB   NULL,
    logo_type     VARCHAR(30)  NULL,
    updated_by    INT          NULL,
    updated_on    DATETIME     NULL
);
