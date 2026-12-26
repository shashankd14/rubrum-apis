package com.steel.product.trading.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.steel.product.trading.bulkupload.BulkUploadException;
import com.steel.product.trading.bulkupload.BulkUploadService;
import com.steel.product.trading.bulkupload.BulkUploadTemplateService;
import com.steel.product.trading.bulkupload.BulkUploadType;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Excel templates and bulk upload of the seller masters. Each master has its own pair of endpoints. */
@RestController
@Tag(name = "Bulk Upload", description = "Bulk Upload")
@RequestMapping("/bulk-upload")
public class BulkUploadController {
    private static final MediaType XLSX = MediaType
            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final BulkUploadService uploadService;
    private final BulkUploadTemplateService templateService;

    public BulkUploadController(BulkUploadService uploadService, BulkUploadTemplateService templateService) {
        this.uploadService = uploadService;
        this.templateService = templateService;
    }

    @PostMapping(value = "/material", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadMaterials(@RequestParam("file") MultipartFile file, @RequestParam("userId") Integer userId) {
        return uploadService.upload(BulkUploadType.MATERIAL, file, userId);
    }

    @PostMapping(value = "/vendor", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadVendors(@RequestParam("file") MultipartFile file, @RequestParam("userId") Integer userId) {
        return uploadService.upload(BulkUploadType.VENDOR, file, userId);
    }

    @PostMapping(value = "/location", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadLocations(@RequestParam("file") MultipartFile file, @RequestParam("userId") Integer userId) {
        return uploadService.upload(BulkUploadType.LOCATION, file, userId);
    }

    @PostMapping(value = "/customer", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadCustomers(@RequestParam("file") MultipartFile file, @RequestParam("userId") Integer userId) {
        return uploadService.upload(BulkUploadType.CUSTOMER, file, userId);
    }

    @PostMapping(value = "/weighbridge", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadWeighbridges(@RequestParam("file") MultipartFile file, @RequestParam("userId") Integer userId) {
        return uploadService.upload(BulkUploadType.WEIGHBRIDGE, file, userId);
    }

    @GetMapping("/material/template")
    public ResponseEntity<byte[]> materialTemplate() {
        return template(BulkUploadType.MATERIAL);
    }

    @GetMapping("/vendor/template")
    public ResponseEntity<byte[]> vendorTemplate() {
        return template(BulkUploadType.VENDOR);
    }

    @GetMapping("/location/template")
    public ResponseEntity<byte[]> locationTemplate() {
        return template(BulkUploadType.LOCATION);
    }

    @GetMapping("/customer/template")
    public ResponseEntity<byte[]> customerTemplate() {
        return template(BulkUploadType.CUSTOMER);
    }

    @GetMapping("/weighbridge/template")
    public ResponseEntity<byte[]> weighbridgeTemplate() {
        return template(BulkUploadType.WEIGHBRIDGE);
    }

    /** Every rejected row with its Excel row number, column and reason. */
    @ExceptionHandler(BulkUploadException.class)
    public ResponseEntity<Object> rejected(BulkUploadException error) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "fail");
        body.put("message", error.getMessage());
        body.put("totalRows", error.getTotalRows());
        body.put("imported", 0);
        body.put("errors", error.getErrors());
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private ResponseEntity<byte[]> template(BulkUploadType type) {
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + type.getTemplateFileName() + "\"")
                .body(templateService.create(type));
    }
}
