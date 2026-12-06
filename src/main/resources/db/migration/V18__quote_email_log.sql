-- Emails of quotations / proforma invoices sent to customers (PDF attached): who, when and the result.
-- Safe to re-run.

CREATE TABLE IF NOT EXISTS trading_quote_email_log (
    id INT NOT NULL AUTO_INCREMENT,
    enquiry_id INT NOT NULL,
    doc_type VARCHAR(5) NOT NULL,
    sent_to VARCHAR(500) NOT NULL,
    status VARCHAR(10) NOT NULL,
    message VARCHAR(500) NULL,
    sent_by INT NULL,
    sent_on DATETIME NOT NULL,
    PRIMARY KEY (id),
    KEY idx_quote_email_log_enquiry (enquiry_id)
) ENGINE=InnoDB;
