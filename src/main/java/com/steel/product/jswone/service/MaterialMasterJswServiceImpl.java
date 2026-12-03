package com.steel.product.jswone.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import com.steel.product.application.dto.material.MaterialResponseDto;
import com.steel.product.application.dto.materialGradeDto.MaterialGradeDto;
import com.steel.product.jswone.entity.BrandMasterJswEntity;
import com.steel.product.jswone.entity.CategoryMasterJswEntity;
import com.steel.product.jswone.entity.CoatingtypeMasterJswEntity;
import com.steel.product.jswone.entity.FormMasterJswEntity;
import com.steel.product.jswone.entity.GradeMasterJswEntity;
import com.steel.product.jswone.entity.LeafCategoryJswEntity;
import com.steel.product.jswone.entity.ProductMasterJswEntity;
import com.steel.product.jswone.entity.SubCategoryJswEntity;
import com.steel.product.jswone.entity.SubgradeMasterJswEntity;
import com.steel.product.jswone.entity.SurfacetypeMasterJswEntity;
import com.steel.product.jswone.entity.UomMasterJswEntity;
import com.steel.product.jswone.repository.BrandMasterJswRepository;
import com.steel.product.jswone.repository.CategoryMasterJswRepository;
import com.steel.product.jswone.repository.CoatingtypeMasterJswRepository;
import com.steel.product.jswone.repository.FormMasterJswRepository;
import com.steel.product.jswone.repository.GradeMasterJswRepository;
import com.steel.product.jswone.repository.LeafCategoryJswRepository;
import com.steel.product.jswone.repository.MaterialMasterJswRepository;
import com.steel.product.jswone.repository.ProductMasterJswRepository;
import com.steel.product.jswone.repository.SubCategoryJswRepository;
import com.steel.product.jswone.repository.SubGradeJswRepository;
import com.steel.product.jswone.repository.SurfacetypeMasterJswRepository;
import com.steel.product.jswone.repository.UomMasterJswRepository;
import com.steel.product.jswone.request.PipeTubeDimensionRequest;
import com.steel.product.jswone.request.SearchRequest;
import com.steel.product.jswone.response.GradeDTO;
import com.steel.product.jswone.response.PipeTubeMmidResponse;
import com.steel.product.jswone.response.SubGradeDTO;

import lombok.extern.log4j.Log4j2;

@Service
@Log4j2
public class MaterialMasterJswServiceImpl implements MaterialMasterJswService {

	@Autowired
	CategoryMasterJswRepository categoryRepository;

	@Autowired
	ProductMasterJswRepository productRepository;

	@Autowired
	SubCategoryJswRepository subCategoryRepository;

	@Autowired
	LeafCategoryJswRepository leafCategoryRepository;

	@Autowired
	BrandMasterJswRepository brandRepository;
	
	@Autowired
	SurfacetypeMasterJswRepository surfaceRepository;
	
	@Autowired
	CoatingtypeMasterJswRepository coatingRepository;
	
	@Autowired
	FormMasterJswRepository formRepository;
	
	@Autowired
	UomMasterJswRepository uomRepository;
	
	@Autowired
	GradeMasterJswRepository gradeRepository;
	
	@Autowired
	SubGradeJswRepository subGradeJswRepository;

	@Autowired
	MaterialMasterJswRepository materialMasterJswRepository;

	@Override
	@Cacheable(value = "categoryList")
	public List<CategoryMasterJswEntity> getCategoryList(SearchRequest searchPageRequest) {
		log.info("In getCategoryList page ");
		List<CategoryMasterJswEntity> pageResult = new ArrayList<>();
		List<Object[]> list = categoryRepository.distinctValues();
		for (Object[] result : list) {
			CategoryMasterJswEntity kk =new CategoryMasterJswEntity();
			kk.setCategoryId(Integer.parseInt(result[0].toString()));
			kk.setCategoryName( result[1].toString());
			pageResult.add(kk);
		}
		return pageResult;
	}

	@Override
	@Cacheable(value = "findSubCategoryByCategoryId")
	public List<SubCategoryJswEntity> findSubCategoryByCategoryId(SearchRequest searchListPageRequest) {
		log.info("In findSubCategoryByCategoryId page ");
		List<SubCategoryJswEntity> kk = subCategoryRepository.findByCategoryId(searchListPageRequest.getCategoryId());
		return kk;
	}

	@Override
	@Cacheable(value = "findLeafCategoryBySubcategoryId")
	public List<LeafCategoryJswEntity> findLeafCategoryBySubcategoryId(SearchRequest searchPageRequest) {
		log.info("In findLeafCategoryBySubcategoryId page ");
		List<LeafCategoryJswEntity> kk = leafCategoryRepository.findBySubcategoryId(searchPageRequest.getSubcategoryId());
		return kk;
	}

	@Override
	@Cacheable(value = "findBrandByLeafcategoryId")
	public List<BrandMasterJswEntity> findBrandByLeafcategoryId(SearchRequest searchPageRequest) {
		log.info("In findBrandByLeafcategoryId page ");
		List<BrandMasterJswEntity> kk = brandRepository.findByLeafcategoryId(searchPageRequest.getLeafcategoryId());
		return kk;
	}

	@Override
	@Cacheable(value = "surfaceListByProduct")
	public List<SurfacetypeMasterJswEntity> getSurfaceListByProduct(SearchRequest searchPageRequest) {
		log.info("In getSurfaceListByProduct page ");
		List<SurfacetypeMasterJswEntity> pageResult = surfaceRepository.findByProductId(searchPageRequest.getProductId());
		return pageResult;
	}
	
	@Override
	@Cacheable(value = "coatingListByProduct")
	public List<CoatingtypeMasterJswEntity> getCoatingListByProduct(SearchRequest searchPageRequest) {
		log.info("In getCoatingListByProduct page ");
		List<CoatingtypeMasterJswEntity> pageResult = coatingRepository.findByProductId(searchPageRequest.getProductId());
		return pageResult;
	}

	@Override
	@Cacheable(value = "uomListByProduct")
	public List<UomMasterJswEntity> getUomListByProduct(SearchRequest searchPageRequest) {
		log.info("In getUomListByProduct page ");
		List<UomMasterJswEntity> pageResult = uomRepository.findByProductId(searchPageRequest.getProductId());
		return pageResult;
	}

	@Override
	@Cacheable(value = "formListByProduct")
	public List<FormMasterJswEntity> getFormListByProduct(SearchRequest searchPageRequest) {
		log.info("In getFormListByProduct page ");
		List<FormMasterJswEntity> pageResult = formRepository.findByProductId(searchPageRequest.getProductId());
		return pageResult;
	}

	@Override
	@Cacheable(value = "gradeListByProduct")
	public List<GradeMasterJswEntity> getGradeListByProduct(SearchRequest searchPageRequest) {
		log.info("In getGradeListByProduct page ");
		List<GradeMasterJswEntity> pageResult = gradeRepository.findByProductId(searchPageRequest.getProductId());
		return pageResult;
	}

	@Override
	@Cacheable(value = "subGradeListByGrade")
	public List<SubgradeMasterJswEntity> getSubGradeListByGrade(SearchRequest searchPageRequest) {
		log.info("In getSubGradeListByGrade page ");
		List<SubgradeMasterJswEntity> kk = subGradeJswRepository.findSubgradesByGradeId(searchPageRequest.getGradeId() );
		return kk;
	}

	@Override
	@Cacheable(value = "productListByBrand")
	public List<ProductMasterJswEntity> getProductListByBrand(SearchRequest searchPageRequest) {
		log.info("In getProductListByBrand page ");
		List<ProductMasterJswEntity> pageResult = productRepository.findByBrandId(searchPageRequest.getBrandId() );
		return pageResult;
	}

	@Override
	@Cacheable(value = "productList")
	public List<ProductMasterJswEntity> getProductList() {
		log.info("In getAllProductList page ");
		List<ProductMasterJswEntity> pageResult = new ArrayList<>();
		List<Object[]> list = productRepository.distinctValues();
		for (Object[] result : list) {
			ProductMasterJswEntity kk =new ProductMasterJswEntity();
			kk.setProductId( Integer.parseInt(result[0].toString()));
			kk.setProductName( result[1].toString());
			pageResult.add(kk);
		}
		return pageResult;
	}

	@Override
	@Cacheable(value = "gradesList")
	public List<GradeMasterJswEntity> getGradesList() {
		log.info("In getGradesList page ");
		List<GradeMasterJswEntity> pageResult = new ArrayList<>();
		List<Object[]> list = gradeRepository.distinctValues();
		for (Object[] result : list) {
			GradeMasterJswEntity kk =new GradeMasterJswEntity();
			kk.setGradeId( Integer.parseInt(result[0].toString()));
			kk.setGradeName(result[1].toString());
			pageResult.add(kk);
		}
		return pageResult;
	}

	@Override
	@Cacheable(value = "productsMap")
	public Map<Integer, String> getProductsMap() {
		log.info("In getProductsMap page ");
		List<Object[]> list = productRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "categoryMap")
	public Map<Integer, String> getCategoryMap() {
		log.info("In getCategoryMap page ");
		List<Object[]> list = categoryRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "subCategoryMap")
	public Map<Integer, String> getSubCategoryMap() {
		log.info("In getSubCategoryMap page ");
		List<Object[]> list = subCategoryRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "leafCategoryMap")
	public Map<Integer, String> getLeafCategoryMap() {
		log.info("In getLeafCategoryMap page ");
		List<Object[]> list = leafCategoryRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "coatingMap")
	public Map<Integer, String> getCoatingMap() {
		log.info("In getCoatingMap page ");
		List<Object[]> list = coatingRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "surfaceMap")
	public Map<Integer, String> getSurfaceMap() {
		log.info("In getSurfaceMap page ");
		List<Object[]> list = surfaceRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "uomMap")
	public Map<Integer, String> getUomMap() {
		log.info("In getUomMap page ");
		List<Object[]> list = uomRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "gradeMap")
	public Map<Integer, String> getGradeMap() {
		log.info("In getGradeMap page ");
		List<Object[]> list = gradeRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "subGradeMap")
	public Map<Integer, String> getSubGradeMap() {
		log.info("In getSubGradeMap page ");
		List<Object[]> list = subGradeJswRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "brandMap")
	public Map<Integer, String> getBrandMap() {
		log.info("In getBrandMap page ");
		List<Object[]> list = brandRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "formMap")
	public Map<Integer, String> getFormMap() {
		log.info("In getFormMap page ");
		List<Object[]> list = formRepository.distinctValues();
		Map<Integer, String> map = new HashMap<Integer, String>(list.size());
		for (Object[] result : list) {
			map.put(Integer.parseInt(result[0].toString()), result[1].toString());
		}
		return map;
	}

	@Override
	@Cacheable(value = "productName")
	public MaterialResponseDto getProductName(String mmId) {
		log.info("In getProductName page ");
		MaterialResponseDto productName = null;
		List<Object[]> productNameList = productRepository.getProductName(mmId);
		for (Object[] result : productNameList) {
			productName = new MaterialResponseDto();
			productName.setMatId(result[0] != null ? (Integer) result[0] : null);
			productName.setDescription(result[1] != null ? (String) result[1] : null);
			productName.setMmDescConcatenated(result[2] != null ? (String) result[2] : null);
		}
		return productName;
	}
	
	@Override
	@Cacheable(value = "subGradeName")
	public MaterialGradeDto getSubGradeName(String mmId) {
		log.info("In getSubGradeName page ");
		MaterialGradeDto productName = null;
		List<Object[]> productNameList = gradeRepository.getSubGradeName(mmId) ;
		for (Object[] result : productNameList) {
			productName = new MaterialGradeDto();
			productName.setGradeId( result[0] != null ? (Integer) result[0] : null);
			productName.setSubGradeName( result[1] != null ? (String) result[1] : null);
		}
		return productName;
	}
	
	@Override
	@Cacheable(value = "gradeName")
	public MaterialGradeDto getGradeName(String mmId) {
		log.info("In getGradeName page ");
		MaterialGradeDto productName = null;
		List<Object[]> productNameList = gradeRepository.getGradeName(mmId) ;
		for (Object[] result : productNameList) {
			productName = new MaterialGradeDto();
			productName.setGradeId( result[0] != null ? (Integer) result[0] : null);
			productName.setGradeName( result[1] != null ? (String) result[1] : null);
		}
		return productName;
	}

	@Override
	@Cacheable(value = "gradeProductName")
	public MaterialResponseDto getGradeProductName(String mmId) {
		log.info("In getGradeProductName page ");
		MaterialResponseDto materialResponseDto = null;
		List<Object[]> productNameList = gradeRepository.getGradeProductName(mmId);
		for (Object[] result : productNameList) {
			materialResponseDto = new MaterialResponseDto();
			materialResponseDto.setDescription(result[0] != null ? (String) result[0] : null);
			materialResponseDto.setMatId(result[2] != null ? (Integer) result[2] : null);
		    MaterialGradeDto materialGrade=new MaterialGradeDto();
		    materialGrade.setGradeName(result[1] != null ? (String) result[1] : null);
		    materialGrade.setGradeId(result[3] != null ? (Integer) result[3] : null);
		    materialResponseDto.setMaterialGrade(materialGrade);
		}
		return materialResponseDto;
	}

	@Override
	@Cacheable(value = "getGradeById")
	public GradeMasterJswEntity getGradeById(Integer gradeId) {
		log.info("In getGradeById page ");
		Optional<GradeMasterJswEntity> list = gradeRepository.findById(gradeId);
		GradeMasterJswEntity kk = new GradeMasterJswEntity();
		if (list.isPresent()) {
			kk = list.get();
		}
		return kk;
	}

	@Override
	@Cacheable(value = "getProductById")
	public ProductMasterJswEntity getProductById(Integer gradeId) {
		log.info("In getProductById page ");
		Optional<ProductMasterJswEntity> list = productRepository.findById(gradeId);
		ProductMasterJswEntity kk = new ProductMasterJswEntity();
		if (list.isPresent()) {
			kk = list.get();
		}
		return kk;
	}
	
	@Override
	@Cacheable(value = "gradeWithSubGradesByBrand")
	public List<GradeDTO> getGradeWithSubGradesByBrand(int brand) {
	    log.info("In getGradeWithSubGradesByBrand page ");
	    List<Object[]> rows = subGradeJswRepository.gradeWithSubGradesByBrand(brand);

	    Map<Integer, GradeDTO> gradeMap = new LinkedHashMap<>();
	    for (Object[] row : rows) {
	        Integer gradeId = (Integer) row[0];
	        String gradeName = (String) row[1];
	        Integer subgradeId = (Integer) row[2];
	        String subgradeName = (String) row[3];

	        GradeDTO grade = gradeMap.computeIfAbsent(gradeId, id -> {
	            GradeDTO g = new GradeDTO();
	            g.setGradeId(id);
	            g.setGradeName(gradeName);
	            return g;
	        });

	        if (subgradeId != null) {
	            grade.getSubgradesList().add(new SubGradeDTO(subgradeId, subgradeName));
	        }
	    }

	    return new ArrayList<>(gradeMap.values());
	}

	// ===================== Pipe / Tube dimensions (CHS / SHS / RHS) =====================

	/** Dimensions shown on the planning screen for each pipe / tube product type, in display order. */
	private static final Map<String, List<String>> PIPE_TUBE_DIMENSIONS = new LinkedHashMap<>();
	static {
		PIPE_TUBE_DIMENSIONS.put("CHS", Arrays.asList("diameter", "thickness"));
		PIPE_TUBE_DIMENSIONS.put("SHS", Arrays.asList("side", "thickness"));
		PIPE_TUBE_DIMENSIONS.put("RHS", Arrays.asList("length", "breadth", "thickness"));
	}

	/**
	 * Material master column holding each dimension:
	 * diameter = o_diameter, side = width, length = length, breadth = width, thickness = thickness.
	 */
	private static BigDecimal pipeTubeDimensionValue(PipeTubeMmidResponse mmid, String dimension) {
		switch (dimension) {
		case "diameter":
			return mmid.getODiameter();
		case "side":
		case "breadth":
			return mmid.getWidth();
		case "length":
			return mmid.getLength();
		case "thickness":
			return mmid.getThickness();
		default:
			return null;
		}
	}

	private static BigDecimal requestedDimensionValue(PipeTubeDimensionRequest request, String dimension) {
		switch (dimension) {
		case "diameter":
			return request.getDiameter();
		case "side":
			return request.getSide();
		case "length":
			return request.getLength();
		case "breadth":
			return request.getBreadth();
		case "thickness":
			return request.getThickness();
		default:
			return null;
		}
	}

	/**
	 * Words that mark a pipe / tube MMID in product name or MM description (MySQL regexp, upper case).
	 * Rows found with it are then classified per shape by {@link #pipeTubeShape}.
	 */
	private static final String PIPE_TUBE_KEYWORDS = "CHS|SHS|RHS|PIPE|TUBE|HOLLOW|CIRCULAR|ROUND|SQUARE|RECTANG";

	/**
	 * CHS / SHS / RHS for an MMID from its product name and MM description. Explicit codes win, then
	 * shape words; a plain pipe / tube / hollow section without a shape word is taken as round (CHS).
	 */
	static String pipeTubeShape(String productName, String mmDescription) {
		String text = ((productName == null ? "" : productName) + " " + (mmDescription == null ? "" : mmDescription))
				.toUpperCase();
		if (text.contains("SHS")) {
			return "SHS";
		}
		if (text.contains("RHS")) {
			return "RHS";
		}
		if (text.contains("CHS")) {
			return "CHS";
		}
		if (text.contains("SQUARE")) {
			return "SHS";
		}
		if (text.contains("RECTANG")) {
			return "RHS";
		}
		if (text.contains("CIRCULAR") || text.contains("ROUND") || text.contains("PIPE") || text.contains("TUBE")
				|| text.contains("HOLLOW")) {
			return "CHS";
		}
		return null;
	}

	/** How many nearest MMIDs are returned when dimensions are requested. */
	private static final int MAX_PIPE_TUBE_RECOMMENDATIONS = 15;

	/** Drops trailing zeros without going to scientific notation (50.00 -> 50, not 5E+1). */
	private static BigDecimal plain(BigDecimal value) {
		BigDecimal stripped = value.stripTrailingZeros();
		return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
	}

	private static boolean isPositive(BigDecimal value) {
		return value != null && value.compareTo(BigDecimal.ZERO) > 0;
	}

	private static BigDecimal toBigDecimal(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof BigDecimal) {
			return (BigDecimal) value;
		}
		return new BigDecimal(value.toString());
	}

	private static String toStr(Object value) {
		return value == null ? null : value.toString();
	}

	@Override
	public Map<String, Object> getPipeTubeDimensions(PipeTubeDimensionRequest request) {
		String productType = request.getProductType() == null ? "" : request.getProductType().trim().toUpperCase();
		List<String> dimensionFields = PIPE_TUBE_DIMENSIONS.get(productType);
		if (dimensionFields == null) {
			throw new IllegalArgumentException("productType must be one of " + PIPE_TUBE_DIMENSIONS.keySet());
		}
		log.info("In getPipeTubeDimensions, productType = " + productType);

		List<Object[]> rows = materialMasterJswRepository.findPipeTubeMaterials(PIPE_TUBE_KEYWORDS);
		int shapeMismatch = 0;
		int missingDimension = 0;

		// Requested dimensions: only those relevant to the product type, and > 0.
		Map<String, BigDecimal> requested = new LinkedHashMap<>();
		for (String dimension : dimensionFields) {
			BigDecimal value = requestedDimensionValue(request, dimension);
			if (isPositive(value)) {
				requested.put(dimension, value);
			}
		}

		// Build rows; keep only MMIDs where every relevant dimension is configured (valid).
		List<PipeTubeMmidResponse> mmids = new ArrayList<>();
		for (Object[] row : rows) {
			PipeTubeMmidResponse mmid = new PipeTubeMmidResponse();
			mmid.setMmId(toStr(row[0]));
			mmid.setMmDescription(toStr(row[1]));
			mmid.setProductName(toStr(row[2]));
			mmid.setBrandName(toStr(row[3]));
			mmid.setGradeName(toStr(row[4]));
			mmid.setSubgradeName(toStr(row[5]));
			mmid.setThickness(toBigDecimal(row[6]));
			mmid.setWidth(toBigDecimal(row[7]));
			mmid.setLength(toBigDecimal(row[8]));
			mmid.setODiameter(toBigDecimal(row[9]));
			mmid.setNb(toBigDecimal(row[10]));
			mmid.setIDiameter(toBigDecimal(row[11]));

			if (!productType.equals(pipeTubeShape(mmid.getProductName(), mmid.getMmDescription()))) {
				shapeMismatch++;
				continue;
			}

			boolean valid = true;
			for (String dimension : dimensionFields) {
				BigDecimal value = pipeTubeDimensionValue(mmid, dimension);
				if (!isPositive(value)) {
					valid = false;
					break;
				}
			}
			if (!valid) {
				missingDimension++;
				continue;
			}

			if (!requested.isEmpty()) {
				BigDecimal deviation = BigDecimal.ZERO;
				boolean exact = true;
				for (Map.Entry<String, BigDecimal> entry : requested.entrySet()) {
					BigDecimal value = pipeTubeDimensionValue(mmid, entry.getKey());
					BigDecimal diff = value.subtract(entry.getValue());
					mmid.getDifference().put(entry.getKey(), plain(diff));
					if (diff.compareTo(BigDecimal.ZERO) != 0) {
						exact = false;
					}
					// relative difference, so thickness and diameter weigh alike
					deviation = deviation.add(diff.abs().divide(entry.getValue(), 6, RoundingMode.HALF_UP));
				}
				mmid.setExactMatch(exact);
				mmid.setDeviation(deviation.setScale(6, RoundingMode.HALF_UP));
			}
			mmids.add(mmid);
		}

		log.info("getPipeTubeDimensions " + productType + ": " + rows.size() + " pipe/tube MMIDs found, "
				+ shapeMismatch + " of another shape, " + missingDimension + " missing " + dimensionFields
				+ ", " + mmids.size() + " listed");

		// Nearest first (exact matches have deviation 0), then by MM_ID.
		mmids.sort(Comparator.comparing(PipeTubeMmidResponse::getDeviation, Comparator.nullsLast(Comparator.naturalOrder()))
				.thenComparing(PipeTubeMmidResponse::getMmId, Comparator.nullsLast(Comparator.naturalOrder())));

		// With dimensions requested, only the nearest MAX_PIPE_TUBE_RECOMMENDATIONS MMIDs are returned;
		// when none matches exactly, all of them are flagged recommended.
		boolean exactMatchFound = mmids.stream().anyMatch(PipeTubeMmidResponse::isExactMatch);
		List<PipeTubeMmidResponse> content = mmids;
		Map<String, BigDecimal> recommendedDimension = null;
		if (!requested.isEmpty()) {
			content = new ArrayList<>(mmids.subList(0, Math.min(MAX_PIPE_TUBE_RECOMMENDATIONS, mmids.size())));
			if (!exactMatchFound && !content.isEmpty()) {
				content.forEach(mmid -> mmid.setRecommended(true));
				recommendedDimension = new LinkedHashMap<>();
				for (String dimension : dimensionFields) {
					recommendedDimension.put(dimension, plain(pipeTubeDimensionValue(content.get(0), dimension)));
				}
			}
		}

		String message;
		if (mmids.isEmpty()) {
			message = "No active " + productType + " dimensions are configured in the material master";
		} else if (requested.isEmpty()) {
			message = "Active " + productType + " dimensions";
		} else if (exactMatchFound) {
			message = "Exact dimension match found";
		} else {
			message = "No exact dimension match; " + content.size() + " nearest dimensions recommended";
		}

		Map<String, Object> response = new LinkedHashMap<>();
		response.put("productType", productType);
		response.put("dimensionFields", dimensionFields);
		response.put("requestedDimensions", requested);
		response.put("exactMatchFound", exactMatchFound);
		response.put("recommendationAvailable", recommendedDimension != null);
		response.put("recommendedDimension", recommendedDimension != null ? recommendedDimension : Collections.emptyMap());
		response.put("message", message);
		response.put("totalItems", content.size());
		response.put("content", content);
		return response;
	}
}
