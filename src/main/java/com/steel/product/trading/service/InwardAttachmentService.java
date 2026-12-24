package com.steel.product.trading.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.steel.product.application.service.AWSS3Service;
import com.steel.product.trading.repository.SellerAttachmentRepository;
import lombok.extern.log4j.Log4j2;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.*;

@Service
@Log4j2
public class InwardAttachmentService {
    private static final String INWARD = "INWARD";
    private static final String VEHICLE = "VEHICLE";
    public static final String DOCUMENT = "DOCUMENT";
    public static final String QC_CERTIFICATE = "QC_CERTIFICATE";
    public static final String ITEM_IMAGE = "ITEM_IMAGE";
    public static final String WEIGHMENT_SLIP = "WEIGHMENT_SLIP";
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList("application/pdf", "image/jpeg", "image/png", "image/webp"));
    private final AWSS3Service storage;
    private final ObjectMapper mapper;
    private final JdbcTemplate jdbc;
    private final SellerAttachmentRepository attachments;

    public InwardAttachmentService(AWSS3Service storage, ObjectMapper mapper, JdbcTemplate jdbc, SellerAttachmentRepository attachments) {
        this.storage = storage;
        this.mapper = mapper;
        this.jdbc = jdbc;
        this.attachments = attachments;
    }

    /** S3 folder for each part of the inward screen (reseller/inward/<part>/...). */
    private static final Map<String, String> PARTS = new HashMap<>();
    static {
        PARTS.put(DOCUMENT, "logistics-documents");
        PARTS.put(ITEM_IMAGE, "item-images");
        PARTS.put(QC_CERTIFICATE, "qc-certificates");
        PARTS.put(WEIGHMENT_SLIP, "weighment-slips");
    }
    private static final String KEY_PREFIX = "reseller/inward/";
    private static final String LEGACY_KEY_PREFIX = "inward_";

    /** Keys this service created: the current folder layout, or the older flat "inward_" keys. */
    static boolean isInwardKey(Object key) {
        return key instanceof String && (((String) key).startsWith(KEY_PREFIX) || ((String) key).startsWith(LEGACY_KEY_PREFIX))
            && !((String) key).contains("..");
    }

    public Map<String, Object> upload(MultipartFile file, String part) throws IOException {
        String folder = PARTS.get(part == null || part.trim().isEmpty() ? DOCUMENT : part.trim().toUpperCase());
        if (folder == null) throw new IllegalArgumentException("Unknown attachment part: " + part);
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024 || !TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException("Choose a PDF, JPG, PNG or WebP file up to 10 MB.");
        }
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("attachment");
        String key = storage.uploadResellerFile("inward", folder, file);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("key", key);
        result.put("name", name);
        result.put("size", file.getSize());
        result.put("type", file.getContentType());
        result.put("url", storage.generatePresignedUrlForTrading(key));
        return result;
    }

    public List<Map<String, Object>> normalize(String json) {
        try {
            List<Map<String, Object>> files = read(json);
            if (files.size() > 20) throw new IllegalArgumentException("A maximum of 20 attachments is allowed.");
            for (Map<String, Object> file : files) {
                if (!isInwardKey(file.get("key"))) {
                    throw new IllegalArgumentException("Invalid inward attachment.");
                }
                file.keySet().retainAll(new HashSet<>(Arrays.asList("key", "name", "size", "type")));
            }
            return files;
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid inward attachment data.", e);
        }
    }

    /** Replaces one kind of file of an inward, or of one of its items when itemchildId is given. */
    public void replace(int inwardId, Integer itemchildId, String type, List<Map<String, Object>> files, Integer userId) {
        attachments.replace(INWARD, type, itemchildId == null ? inwardId : itemchildId, files, userId);
    }

    /** Replaces the weighment slips of an inward vehicle entry. */
    public void replaceVehicleSlips(int vehicleEntryId, List<Map<String, Object>> files, Integer userId) {
        attachments.replace(VEHICLE, WEIGHMENT_SLIP, vehicleEntryId, files, userId);
    }

    /** Weighment slips of an inward vehicle entry, each with a link to open it. */
    public List<Map<String, Object>> loadVehicleSlips(int vehicleEntryId) {
        List<Map<String, Object>> files = attachments.load(VEHICLE, WEIGHMENT_SLIP, vehicleEntryId);
        files.forEach(this::addUrl);
        return files;
    }

    private void addUrl(Map<String, Object> file) {
        if (isInwardKey(file.get("key"))) file.put("url", storage.generatePresignedUrlForTrading((String) file.get("key")));
    }

    public Map<String, String> loadWithUrls(Collection<Integer> inwardIds) {
        Map<String, List<Map<String, Object>>> grouped = new HashMap<>();
        for (SellerAttachmentRepository.InwardFile row : attachments.loadInwards(inwardIds)) {
            addUrl(row.file);
            grouped.computeIfAbsent(lookupKey(row.inwardId, row.itemchildId, row.subModule), k -> new ArrayList<>()).add(row.file);
        }
        Map<String, String> result = new HashMap<>();
        for (Map.Entry<String, List<Map<String, Object>>> entry : grouped.entrySet()) {
            try {
                result.put(entry.getKey(), mapper.writeValueAsString(entry.getValue()));
            } catch (IOException e) {
                throw new IllegalStateException("Unable to read inward attachments.", e);
            }
        }
        return result;
    }

    public static String lookupKey(Integer inwardId, Integer itemchildId, String type) {
        return type + ":" + inwardId + ":" + (itemchildId == null ? "" : itemchildId);
    }

    public int migrateLegacy() {
        int migrated = 0;
        List<String> skipped = new ArrayList<>();
        for (String[] column : new String[][] { { "documents_json", DOCUMENT }, { "qc_certificates_json", QC_CERTIFICATE } }) {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT i.inward_id, i." + column[0] + " AS files FROM trading_inward i "
                + "WHERE i." + column[0] + " IS NOT NULL AND i." + column[0] + " <> '' AND i." + column[0] + " <> '[]' AND NOT EXISTS "
                + "(SELECT 1 FROM trading_seller_attachment a WHERE a.module = 'INWARD' AND a.reference_id = i.inward_id AND a.sub_module = ?)", column[1]);
            for (Map<String, Object> row : rows) {
                List<Map<String, Object>> files = legacy(row.get("files"));
                if (files == null) { skipped.add("inward " + row.get("inward_id")); continue; }
                replace(((Number) row.get("inward_id")).intValue(), null, column[1], files, null);
                migrated++;
            }
        }
        List<Map<String, Object>> images = jdbc.queryForList("SELECT c.inwardid, c.itemchild_id, c.images_json AS files FROM trading_inward_items c "
            + "WHERE c.images_json IS NOT NULL AND c.images_json <> '' AND c.images_json <> '[]' AND NOT EXISTS "
            + "(SELECT 1 FROM trading_seller_attachment a WHERE a.module = 'INWARD' AND a.reference_id = c.itemchild_id AND a.sub_module = ?)", ITEM_IMAGE);
        for (Map<String, Object> row : images) {
            List<Map<String, Object>> files = legacy(row.get("files"));
            if (files == null) { skipped.add("item " + row.get("itemchild_id")); continue; }
            replace(((Number) row.get("inwardid")).intValue(), ((Number) row.get("itemchild_id")).intValue(), ITEM_IMAGE, files, null);
            migrated++;
        }
        if (!skipped.isEmpty()) log.warn("Inward attachments not migrated, invalid legacy JSON for {}", skipped);
        return migrated;
    }

    private List<Map<String, Object>> legacy(Object json) {
        try {
            return read(json == null ? null : json.toString());
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    private List<Map<String, Object>> read(String json) throws IOException {
        if (json == null || json.trim().isEmpty()) return new ArrayList<>();
        List<Map<String, Object>> files = mapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        if (files == null || files.stream().anyMatch(Objects::isNull)) throw new IllegalArgumentException("Invalid inward attachment data.");
        return files;
    }
}
