package com.steel.product.jswone.repository;

import com.steel.product.jswone.entity.MaterialMasterJswEntity;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MaterialMasterJswRepository 
	extends PagingAndSortingRepository<MaterialMasterJswEntity, Long>, JpaSpecificationExecutor<MaterialMasterJswEntity> {
	
	@Query(value = "select material.material_id, mm_id, mm_description, "
			+ " category_name,  "
			+ " material.subcategory_id, subcategory_name,   "
			+ " material.leafcategory_id,leafcategory_name,  "
			+ " material.brand_id, brand_name,  "
			+ " material.producttype_id, product_name,  "
			+ " material.grade_id, grade_name,  "
			+ " material.subgrade_id, subgrade_name,  "
			+ " material.form_id, form_name,  "
			+ " material.uom_id, uom_name,  "
			+ " material.surfacetype_id, surfacetype_name,  "
			+ " material.coatingtype_id, coatingtype,  "
			+ " material.diameter,   "
			+ " material.thickness,   "
			+ " material.width,   "
			+ " material.length,   "
			+ " material.spangle_type,   "
			+ " material.colour,   "
			+ " CAST(material.hsn AS CHAR),   "
			+ " material.tax,   "
			+ " CAST(material.variant_key AS CHAR), o_diameter,nb,i_diameter,material.category_id "
			+ " from jsw_material_master material    "
			+ " left outer join jsw_category_master category on category.category_id=material.category_id  "
			+ " left outer join jsw_subcategory_master subcat on subcat.subcategory_id=material.subcategory_id  "
			+ " left outer join jsw_leafcategory_master leaf on leaf.leafcategory_id =material.leafcategory_id  "
			+ " left outer join jsw_brand_master brand on brand.brand_id=material.brand_id  "
			+ " left outer join jsw_product_master product on product.product_id=material.producttype_id  "
			+ " left outer join jsw_grade_master grade on grade.grade_id=material.grade_id  "
			+ " left outer join jsw_subgrade_master subgrade on subgrade.subgrade_id=material.subgrade_id  "
			+ " left outer join jsw_form_master form on form.form_id=material.form_id  "
			+ " left outer join jsw_uom_master uom on uom.uom_id = material.uom_id  "
			+ " left outer join jsw_surfacetype_master surface on surface.surfacetype_id = material.surfacetype_id  "
			+ " left outer join jsw_coatingtype_master  coating on coating.coatingtype_id = material.coatingtype_id  "
			+ " where 1=1 and material.mm_id like %:mmid% order by material_id desc"  ,
		countQuery = "SELECT count(distinct material.material_id) "
			+ " from jsw_material_master material    "
			+ " left outer join jsw_category_master category on category.category_id=material.category_id  "
			+ " left outer join jsw_subcategory_master subcat on subcat.subcategory_id=material.subcategory_id  "
			+ " left outer join jsw_leafcategory_master leaf on leaf.leafcategory_id =material.leafcategory_id  "
			+ " left outer join jsw_brand_master brand on brand.brand_id=material.brand_id  "
			+ " left outer join jsw_product_master product on product.product_id=material.producttype_id  "
			+ " left outer join jsw_grade_master grade on grade.grade_id=material.grade_id  "
			+ " left outer join jsw_subgrade_master subgrade on subgrade.subgrade_id=material.subgrade_id  "
			+ " left outer join jsw_form_master form on form.form_id=material.form_id  "
			+ " left outer join jsw_uom_master uom on uom.uom_id = material.uom_id  "
			+ " left outer join jsw_surfacetype_master surface on surface.surfacetype_id = material.surfacetype_id  "
			+ " left outer join jsw_coatingtype_master  coating on coating.coatingtype_id = material.coatingtype_id  "
			+ " where 1=1  and material.mm_id like %:mmid% ", nativeQuery = true)
	Page<Object[]> materialSearchBymmid(@Param("mmid") String mmid,  Pageable pageable);

	List<MaterialMasterJswEntity> findByMmId(String mmid);

	MaterialMasterJswEntity findFirstByMmId(String mmid);

	MaterialMasterJswEntity findFirstByMmDescription(String mmDescription);

	/** Max of each part of MM_IDs shaped 'NNNN-NNNNN-NNNNNNNN': [product code, grade code, running number]. */
	@Query(value = "select max(cast(substring_index(mm_id, '-', 1) as unsigned)), "
			+ " max(cast(substring_index(substring_index(mm_id, '-', 2), '-', -1) as unsigned)), "
			+ " max(cast(substring_index(mm_id, '-', -1) as unsigned)) "
			+ " from jsw_material_master where mm_id regexp '^[0-9]+-[0-9]+-[0-9]+$'", nativeQuery = true)
	List<Object[]> findMaxMmIdParts();
	
	@Query(value = "select producttype_id, grade_id, subgrade_id, brand_id, material, gradename, subgradename,brandname from ("
			+ " select distinct mat.producttype_id, mat.grade_id, mat.subgrade_id, mat.brand_id, "
			+ " (select product.product_name from jsw_product_master product where product.product_id=mat.producttype_id limit 1 ) as material, "
			+ " (select grade.grade_name from jsw_grade_master grade where grade.grade_id=mat.grade_id limit 1) as gradename, "
			+ " (select subgrade.subgrade_name from jsw_subgrade_master subgrade where subgrade.subgrade_id=mat.subgrade_id limit 1) as subgradename, "
			+ " (select brand.brand_name from jsw_brand_master brand where brand.brand_id=mat.brand_id limit 1) as brandname "
			+ " from product_tblinwardentry inw, jsw_material_master mat, product_tblpartydetails party"
			+ " where inw.isdeleted=0 and mat.mm_id=inw.mm_id and inw.npartyid=party.npartyid "
			+ "and (case when :status >0 then inw.vstatus=:status else 1=1 end ) "
			+ " ) product where 1=1 ", 
		nativeQuery = true)
	List<Object[]> listAllLocationWiseInwards(@Param("status") int status);

	/**
	 * MMIDs a coil can serve, mirroring findCoilInventory: given brand, plus same subgrade, grade,
	 * thickness and width as the coil's material master, non-sheet form.
	 */
	@Query(value = "select mat.mm_id, mat.length "
			+ " from jsw_material_master mat "
			+ " where mat.brand_id = :brandId "
			+ " and mat.subgrade_id = :subGradeId "
			+ " and mat.grade_id = :gradeId "
			+ " and mat.form_id =21 "
			+ " and mat.thickness = :thickness "
			+ " and mat.width = :width "
			+ " order by mat.length", nativeQuery = true)
	List<Object[]> findMatchingMmidsForCoil(@Param("brandId") Integer brandId,
			@Param("subGradeId") Integer subGradeId,
			@Param("gradeId") Integer gradeId,
			@Param("thickness") java.math.BigDecimal thickness,
			@Param("width") java.math.BigDecimal width);

	/**
	 * Pipe / tube MMIDs of one product type for /material/pipetube/dimensions, nearest to the requested
	 * slit (planning) width first.
	 *
	 * Shape from product name + MM description: SHS / RHS / CHS codes first, then SQUARE -> SHS,
	 * RECTANG -> RHS, CIRCULAR / ROUND / PIPE / TUBE / HOLLOW -> CHS.
	 * Matched dimension per shape: CHS = outside diameter (o_diameter), SHS = side (width),
	 * RHS = length + depth (e.g. 6000 + 80 = 6080).
	 * Only rows with thickness and every dimension of the shape configured (> 0) are returned.
	 * :gradeId / :subgradeId filter when > 0. With :thickness > 0 the nearest thickness ranks first,
	 * then (with :dimension > 0) the nearest planning width, then mm_id.
	 *
	 * Columns: 0 mm_id, 1 mm_description, 2 thickness, 3 depth, 4 width, 5 length, 6 nb, 7 planning_width,
	 * 8 o_diameter
	 */
	@Query(value = "select q.mm_id, q.mm_description, q.thickness, q.depth, q.width, q.length, q.nb, q.planning_width, q.o_diameter "
			+ " from ( "
			+ "   select s.*, "
			+ "     case s.shape "
			+ "       when 'CHS' then s.o_diameter "
			+ "       when 'SHS' then s.width "
			+ "       when 'RHS' then s.length + s.depth "
			+ "     end as planning_width "
			+ "   from ( "
			+ "     select t.*, "
			+ "       case "
			+ "         when t.txt like '%SHS%' then 'SHS' "
			+ "         when t.txt like '%RHS%' then 'RHS' "
			+ "         when t.txt like '%CHS%' then 'CHS' "
			+ "         when t.txt like '%SQUARE%' then 'SHS' "
			+ "         when t.txt like '%RECTANG%' then 'RHS' "
			+ "         when t.txt regexp 'CIRCULAR|ROUND|PIPE|TUBE|HOLLOW' then 'CHS' "
			+ "       end as shape "
			+ "     from ( "
			+ "       select material.mm_id, material.mm_description, "
			+ "         material.thickness, material.depth, material.width, material.length, "
			+ "         material.nb, material.o_diameter, "
			+ "         upper(concat(coalesce(product.product_name, ''), ' ', coalesce(material.mm_description, ''))) as txt "
			+ "       from jsw_material_master material "
			+ "       left outer join jsw_product_master product on product.product_id = material.producttype_id "
			+ "       where material.mm_id is not null "
			+ "         and (:gradeId <= 0 or material.grade_id = :gradeId) "
			+ "         and (:subgradeId <= 0 or material.subgrade_id = :subgradeId) "
			+ "     ) t "
			+ "   ) s "
			+ "   where s.shape = :productType "
			+ "     and s.thickness > 0 "
			+ "     and case s.shape "
			+ "           when 'CHS' then s.o_diameter > 0 "
			+ "           when 'SHS' then s.width > 0 "
			+ "           when 'RHS' then s.length > 0 and s.depth > 0 "
			+ "           else 0 "
			+ "         end "
			+ " ) q "
			+ " order by "
			+ "   case when :thickness > 0 then abs(q.thickness - :thickness) else 0 end, "
			+ "   case when :dimension > 0 then abs(q.planning_width - :dimension) else 0 end, "
			+ "   q.mm_id", nativeQuery = true)
	List<Object[]> findPipeTubeMaterials(@Param("productType") String productType,
			@Param("gradeId") int gradeId,
			@Param("subgradeId") int subgradeId,
			@Param("dimension") java.math.BigDecimal dimension,
			@Param("thickness") java.math.BigDecimal thickness);


	void deleteByMaterialId(Integer materaiId);
}
