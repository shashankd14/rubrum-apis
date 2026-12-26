package com.steel.product.trading.bulkupload;

import static com.steel.product.trading.bulkupload.BulkUploadColumn.choice;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.decimal;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.email;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.gstin;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.pattern;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.phone;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.pincode;
import static com.steel.product.trading.bulkupload.BulkUploadColumn.text;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.steel.product.trading.service.IndianStates;

/**
 * The masters that can be bulk uploaded. To support another one, add it here with its columns and give it an endpoint.
 * Required columns follow the Add screens. The sheet name is also the name SellerMasterExcelImportService saves by.
 */
public enum BulkUploadType {

    MATERIAL("Material",
            text("displayName", "Display Name", "MS Angle 50x50x6").required(),
            text("itemCode", "Item Code", "ANG-50506").required(),
            text("itemHsnCode", "HSN Code", "72165000").required(),
            text("itemGrade", "Grade", "E250").required(),
            text("category", "Category", "Structural Steel", 255,
                    "Category name; a name that does not exist yet is created").required(),
            text("subCategory", "Sub Category", "Angle", 255,
                    "Sub category name; a name that does not exist yet is created"),
            text("manufacturerName", "Manufacturer", "Tata Steel"),
            text("brandName", "Brand", "Tata Structura"),
            choice("canBeProcessed", "Can Be Processed", "Yes", "No"),
            text("applicableProcesses", "Applicable Processes", "Cutting, Slitting", 900,
                    "Process names separated by commas; needs Can Be Processed = Yes"),
            decimal("thickness", "Thickness", "6"),
            choice("thicknessUnit", "Thickness Unit", "MM", "CM", "inch", "meter", "feet"),
            decimal("length", "Length", "6"),
            choice("lengthUnit", "Length Unit", "meter", "feet", "MM", "CM", "inch"),
            decimal("nb", "NB", "50"),
            choice("nbUnit", "NB Unit", "MM", "CM", "inch", "meter", "feet"),
            decimal("od", "OD", "60.3"),
            choice("odUnit", "OD Unit", "MM", "CM", "inch", "meter", "feet"),
            decimal("kgPerPc", "Weight (kg per pc)", "27").required(),
            decimal("kgPerMeter", "Weight (kg per meter)", "4.5"),
            decimal("kgPerMt", "Weight (kg per MT)", "1000")) {
        @Override
        void check(Map<String, String> row, BulkUploadRow target) {
            if (row.containsKey("applicableProcesses") && !"Yes".equals(row.get("canBeProcessed"))) {
                target.reject("Applicable Processes", "needs Can Be Processed = Yes");
            }
            if (row.containsKey("kgPerPc") && Double.parseDouble(row.get("kgPerPc")) <= 0) {
                target.reject("Weight (kg per pc)", "must be greater than 0");
            }
        }

        @Override
        Map<String, String> importValues(Map<String, String> row) {
            return MaterialRowMapper.importValues(row);
        }
    },

    VENDOR("Vendor",
            text("vendorName", "Vendor Name", "Shree Steel Suppliers").required(),
            text("vendorNickName", "Vendor Nick Name", "Shree Steel"),
            text("contactName", "Contact Person", "Ramesh Kumar"),
            phone("phoneNo", "Phone Number", "9876543210"),
            phone("contactNo", "Alternate Phone", "9876543211"),
            email(),
            gstin("gstNumber").required(),
            pattern("panNumber", "PAN", "ABCDE1234F", "Valid 10-character PAN", "[A-Z]{5}[0-9]{4}[A-Z]").required(),
            pattern("tanNumber", "TAN", "BLRA12345B", "Valid 10-character TAN", "[A-Z]{4}[0-9]{5}[A-Z]"),
            address("address1", "Address", "12, Industrial Area").required(),
            city(), state(), pincode().required(),
            text("processTags", "Process Tags", "Cutting,Slitting", 900, "Tags separated by commas")) {
        @Override
        void check(Map<String, String> row, BulkUploadRow target) {
            String gstin = row.get("gstNumber");
            String pan = row.get("panNumber");
            if (gstin != null && pan != null && !gstin.substring(2, 12).equals(pan)) {
                target.reject("PAN", "does not match the GST Number (its characters 3 to 12)");
            }
        }
    },

    LOCATION("Location",
            text("locationName", "Location Name", "Bangalore Warehouse").required(),
            choice("branchType", "Branch Type", "Branch", "Warehouse", "Distribution Center", "Plant").required(),
            address("address1", "Address", "45, Peenya Industrial Area").required(),
            city(), state(), pincode().required(),
            gstin("gstNo"),
            text("contactName", "Contact Person", "Suresh Patil"),
            phone("phoneNo", "Phone Number", "9876543210"),
            phone("contactNo", "Alternate Phone", "9876543211"),
            email()) {
        @Override
        Map<String, String> importValues(Map<String, String> row) {
            // Stored as the code the location screen uses, e.g. DISTRIBUTION_CENTER.
            row.computeIfPresent("branchType", (field, value) -> value.toUpperCase().replace(' ', '_'));
            return row;
        }
    },

    CUSTOMER("Customer",
            text("customerName", "Customer Name", "Global Infra Pvt Ltd").required(),
            text("customerNickName", "Customer Nick Name", "Global Infra").required(),
            gstin("gstNumber").required(),
            text("contactName", "Contact Person", "Anita Sharma"),
            phone("phoneNo", "Phone Number", "9876543210"),
            phone("contactNo", "Secondary Contact Number", "9876543211"),
            email(),
            address("address1", "Address", "8, MG Road").required(),
            city(), state(), pincode().required()) {
        @Override
        Map<String, String> importValues(Map<String, String> row) {
            // The same defaults the Add Customer screen sends.
            row.put("includeRatesinDc", "Y");
            row.put("purchaseReport", "Y");
            return row;
        }
    },

    WEIGHBRIDGE("Weighbridge",
            text("weighbridgeName", "Weighbridge Name", "Peenya Weighbridge").required(),
            phone("contactNo", "Contact Number", "9876543210"),
            address("address1", "Address", "45, Peenya Industrial Area").required(),
            city(), state(), pincode());

    private final String sheetName;
    private final List<BulkUploadColumn> columns;

    BulkUploadType(String sheetName, BulkUploadColumn... columns) {
        this.sheetName = sheetName;
        this.columns = Collections.unmodifiableList(Arrays.asList(columns));
    }

    private static BulkUploadColumn address(String field, String label, String example) {
        return text(field, label, example, 900, "Text, up to 900 characters");
    }

    private static BulkUploadColumn city() {
        return text("city", "City", "Bangalore").required();
    }

    private static BulkUploadColumn state() {
        return BulkUploadColumn.state(IndianStates.names(), IndianStates::name).required();
    }

    /** Rules that need more than one column; only values that passed their own check are in the row. */
    void check(Map<String, String> row, BulkUploadRow target) {
    }

    /** Turns the checked row into the field values SellerMasterExcelImportService saves. */
    Map<String, String> importValues(Map<String, String> row) {
        return row;
    }

    public String getSheetName() {
        return sheetName;
    }

    public List<BulkUploadColumn> getColumns() {
        return columns;
    }

    public String getTemplateFileName() {
        return sheetName + "_Bulk_Upload_Template.xlsx";
    }
}
