-- Convert existing ordinal integer values to string enum names
UPDATE tbl_notification SET channel = 'SYSTEM' WHERE channel = '0';
UPDATE tbl_notification SET channel = 'EMAIL'  WHERE channel = '1';

-- Change column type from SMALLINT to VARCHAR to match @Enumerated(EnumType.STRING)
ALTER TABLE tbl_notification
    MODIFY COLUMN channel VARCHAR(30) NULL;
