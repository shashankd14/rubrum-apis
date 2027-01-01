package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.Instruction;
import com.steel.product.application.entity.KQPPartyTemplateEntity;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface KQPPartyTemplateRepository extends JpaRepository<KQPPartyTemplateEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY_RPT = " (" + CompanyFilter.ID + " = 0 or rpt.company_id is null or rpt.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or ins.companyId is null or ins.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_MAP = " (" + CompanyFilter.ID + " = 0 or kqpmap.companyId is null or kqpmap.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_INWARD = " (" + CompanyFilter.ID + " = 0 or inward.company_id is null or inward.company_id = " + CompanyFilter.ID + ") ";

	@Query("select ins from KQPPartyTemplateEntity ins where ins.kqpEntity.kqpId=:kqpId and " + COMPANY)
	List<KQPPartyTemplateEntity> findByKqpId(@Param("kqpId") Integer kqpId);	

	@Query("select distinct kqpmap from KQPPartyTemplateEntity kqpmap "
			+ " INNER JOIN KQPEntity kqp on kqp.kqpId =kqpmap.kqpEntity.kqpId "
			+ " where " + COMPANY_MAP)
	List<KQPPartyTemplateEntity> findByAll2();	
	
	@Query(value = "SELECT distinct inwardentryid, coilnumber,customerbatchid," + 
			" DATE_FORMAT(createdon,'%d/%m/%Y')," + 
			" (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`)," + 
			" fthickness, grossweight, inward.npartyid, " + 
			" (SELECT rpt.qir_id FROM quality_inspection_report rpt where " + COMPANY_RPT + " and rpt.coil_no=inward.coilnumber limit 1) qirid, " +
			" (SELECT aaa.partyname from product_tblpartydetails aaa where aaa.npartyid=inward.npartyid) , fwidth, " + 
			" (select matdes.`material_code` from `product_tblmatdescription` matdes where matdes.`nmatid` = `inward`.`nmatid` ) " +
			" FROM product_tblinwardentry inward " +
			" WHERE " + COMPANY_INWARD + " and case when :searchText is not null and LENGTH(:searchText) >0 then (inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
			" inward.customerInvoiceNo like %:searchText%) else 1=1 end" + 
			" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end " +
			" order by inward.inwardentryid desc", 
			countQuery = "SELECT count(distinct inwardentryid) FROM product_tblinwardentry inward " +
					" WHERE " + COMPANY_INWARD + " and case when :searchText is not null and LENGTH(:searchText) >0 then (inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
					" inward.customerInvoiceNo like %:searchText%) else 1=1 end " + 
					" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end ", 
			nativeQuery = true)
	Page<Object[]> qirInwardListPage(@Param("searchText") String searchText, @Param("partyIds") List<Integer> partyIds, @Param("partyIdsFlag") boolean partyIdsFlag, Pageable pageable);

	@Query(value = "SELECT distinct part.part_details_id `Plan ID`, coilnumber `Coil No`,customerbatchid `Batch No`," + 
			" DATE_FORMAT(instructiondate,'%d/%m/%Y') `Plan Date`," + 
			" (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`) AS `material_grade`," + 
			" fthickness, part.target_weight, inward.npartyid, " + 
			" (SELECT rpt.qir_id FROM quality_inspection_report rpt where " + COMPANY_RPT + " and rpt.plan_id=part.part_details_id and rpt.stage_name = 'PRE_PROCESSING' limit 1) qirid, " +
			" (SELECT aaa.partyname from product_tblpartydetails aaa where aaa.npartyid=inward.npartyid) partyname, fwidth, "  +
			" (select matdes.`material_code` from `product_tblmatdescription` matdes where matdes.`nmatid` = `inward`.`nmatid`) AS `material_code`, " + 
			" inward.inwardentryid " + 
			" FROM product_part_details part" + 
			" INNER JOIN product_instruction ins ON part.id = ins.part_details_id" + 
			" INNER JOIN product_tblinwardentry inward ON ins.inwardid = inward.inwardentryid" + 
			" WHERE " + COMPANY_INWARD + " and case when :searchText is not null and LENGTH(:searchText) >0 then (inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
			" inward.customerInvoiceNo like %:searchText%) else 1=1 end" + 
			" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end order by inward.inwardentryid desc ",
			countQuery = "SELECT count(distinct part.part_details_id ) FROM product_part_details part" + 
					" INNER JOIN product_instruction ins ON part.id = ins.part_details_id" + 
					" INNER JOIN product_tblinwardentry inward ON ins.inwardid = inward.inwardentryid" + 
					" WHERE " + COMPANY_INWARD + " and case when :searchText is not null and LENGTH(:searchText) >0 then (inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
					" inward.customerInvoiceNo like %:searchText%) else 1=1 end " + 
					" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end  ", 
			nativeQuery = true)
	Page<Object[]> qirPreProcessingListPage(@Param("searchText") String searchText, @Param("partyIds") List<Integer> partyIds, @Param("partyIdsFlag") boolean partyIdsFlag, Pageable pageable);

	@Query(value = "SELECT distinct part.part_details_id `Plan ID`, coilnumber `Coil No`,customerbatchid `Batch No`," + 
			" DATE_FORMAT(instructiondate,'%d/%m/%Y') `Plan Date`," + 
			" (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`) AS `material_grade`," + 
			" fthickness, part.target_weight, inward.npartyid, " + 
			" (SELECT rpt.qir_id FROM quality_inspection_report rpt where " + COMPANY_RPT + " and rpt.plan_id=part.part_details_id and stage_name = 'PROCESSING'limit 1) qirid, " +
			" (SELECT aaa.partyname from product_tblpartydetails aaa where aaa.npartyid=inward.npartyid) partyname, fwidth, "  +
			" (select matdes.`material_code` from `product_tblmatdescription` matdes where matdes.`nmatid` = `inward`.`nmatid`) AS `material_code`, " + 
			" inward.inwardentryid, part.planned_yield_loss_ratio, part.actual_yield_loss_ratio " + 
			" FROM product_part_details part" + 
			" INNER JOIN product_instruction ins ON part.id = ins.part_details_id" + 
			" INNER JOIN product_tblinwardentry inward ON ins.inwardid = inward.inwardentryid" + 
			" WHERE " + COMPANY_INWARD + " and case when :searchText is not null and LENGTH(:searchText) >0 then (inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
			" inward.customerInvoiceNo like %:searchText%) else 1=1 end" + 
			" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end  order by inward.inwardentryid desc", 
			countQuery = "SELECT count(distinct part.part_details_id) FROM product_part_details part " + 
					" INNER JOIN product_instruction ins ON part.id = ins.part_details_id" + 
					" INNER JOIN product_tblinwardentry inward ON ins.inwardid = inward.inwardentryid" + 
					" WHERE " + COMPANY_INWARD + " and case when :searchText is not null and LENGTH(:searchText) >0 then (inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
					" inward.customerInvoiceNo like %:searchText%) else 1=1 end " + 
					" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end ", 
			nativeQuery = true)
	Page<Object[]> qirProcessingListPage(@Param("searchText") String searchText, @Param("partyIds") List<Integer> partyIds, @Param("partyIdsFlag") boolean partyIdsFlag, Pageable pageable);
	
	@Query(value = "SELECT ins FROM Instruction ins where ins.inwardId.coilNumber = :coilNo and ins.partDetails.partDetailsId = :partDetailsId and " + COMPANY)
	List<Instruction> fetchpacketdtls(@Param("coilNo") String coilNo, @Param("partDetailsId") String partDetailsId);
	
	@Query(value = "SELECT ins FROM Instruction ins where ins.inwardId.inwardEntryId = :inwardEntryId and ins.partDetails.partDetailsId = :partDetailsId and " + COMPANY)
	List<Instruction> labelFetchPacketDetails(@Param("inwardEntryId") Integer inwardEntryId, @Param("partDetailsId") String partDetailsId);

	@Query(value = "SELECT DISTINCT coilnumber, DATE_FORMAT(deli.createdon, '%d/%m/%Y'), "
			+ " deli.deliveryid, customerbatchid, totalweight, vehicleno, inward.customerinvoiceno, "
			+ " DATE_FORMAT(inward.dinvoicedate, '%d/%m/%Y'), "
			+ " (SELECT group_concat( distinct `tag_name` SEPARATOR  ', ') FROM product_enduser_tags deli, product_instruction ins WHERE  deli.tag_id = ins.enduser_tag_id and ins.inwardid = inward.inwardentryid group by ins.inwardid ), "
			+ " inward.npartyid, (SELECT rpt.qir_id FROM quality_inspection_report rpt where " + COMPANY_RPT + " and rpt.delivery_chalan_no=deli.deliveryid and rpt.stage_name = 'PRE_DISPATCH' limit 1) qirid, "
			+ " (SELECT aaa.partyname from product_tblpartydetails aaa where aaa.npartyid=inward.npartyid) partyname, fwidth, "  
			+ " (select matdes.`material_code` from `product_tblmatdescription` matdes where matdes.`nmatid` = `inward`.`nmatid`) AS `material_code`, "  
			+ " (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`) AS `material_grade` , " 
			+ " ins.remarks " 
			+ " FROM product_tbl_delivery_details deli, product_instruction ins, product_tblinwardentry inward "
			+ " WHERE deli.deliveryid = ins.deliveryid and ins.inwardid = inward.inwardentryid and " + COMPANY_INWARD + " and "
			+ " case when :searchText is not null and LENGTH(:searchText) >0 then ( deli.deliveryid  like %:searchText% or inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or "
			+ " inward.customerInvoiceNo like %:searchText%) else 1=1 end " 
			+ " and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end "
			+ " order by deli.deliveryid desc", 
			countQuery = "SELECT count(distinct coilnumber) FROM product_tbl_delivery_details deli, product_instruction ins, product_tblinwardentry inward " + 
					" WHERE deli.deliveryid = ins.deliveryid and ins.inwardid = inward.inwardentryid and " + COMPANY_INWARD + " and "+
					" case when :searchText is not null and LENGTH(:searchText) >0 then ( deli.deliveryid  like %:searchText% or inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
					" inward.customerInvoiceNo like %:searchText%) else 1=1 end " + 
					" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end ", 
			nativeQuery = true)
	Page<Object[]> qirPreDispatchList(@Param("searchText") String searchText, @Param("partyIds") List<Integer> partyIds, @Param("partyIdsFlag") boolean partyIdsFlag, Pageable pageable);

	@Query(value = "SELECT DISTINCT coilnumber, DATE_FORMAT(deli.createdon, '%d/%m/%Y'), "
			+ " deli.deliveryid, customerbatchid, totalweight, vehicleno, inward.customerinvoiceno, "
			+ " DATE_FORMAT(inward.dinvoicedate, '%d/%m/%Y'), "
			+ " (SELECT group_concat( distinct `tag_name` SEPARATOR  ', ') FROM product_enduser_tags deli, product_instruction ins WHERE deli.tag_id = ins.enduser_tag_id and ins.inwardid = inward.inwardentryid group by ins.inwardid ), "
			+ " inward.npartyid, (SELECT rpt.qir_id FROM quality_inspection_report rpt where " + COMPANY_RPT + " and rpt.delivery_chalan_no=deli.deliveryid and rpt.stage_name = 'POST_DISPATCH' limit 1) qirid, "
			+ " (SELECT aaa.partyname from product_tblpartydetails aaa where aaa.npartyid=inward.npartyid) partyname, fwidth, "  
			+ " (select matdes.`material_code` from `product_tblmatdescription` matdes where matdes.`nmatid` = `inward`.`nmatid`) AS `material_code`, "  
			+ " (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`) AS `material_grade`,  " 
			+ " ins.remarks " 
			+ " FROM product_tbl_delivery_details deli, product_instruction ins, product_tblinwardentry inward "
			+ " WHERE deli.deliveryid = ins.deliveryid and ins.inwardid = inward.inwardentryid and " + COMPANY_INWARD + " and"
			+ " case when :searchText is not null and LENGTH(:searchText) >0 then ( deli.deliveryid  like %:searchText% or inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or "
			+" inward.customerInvoiceNo like %:searchText%) else 1=1 end " 
			+" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end "
			+" order by deli.deliveryid desc",
			countQuery = "SELECT count(distinct coilnumber) FROM product_tbl_delivery_details deli, product_instruction ins, product_tblinwardentry inward " + 
					" WHERE deli.deliveryid = ins.deliveryid and ins.inwardid = inward.inwardentryid and " + COMPANY_INWARD + " and " + 
					" case when :searchText is not null and LENGTH(:searchText) >0 then ( deli.deliveryid  like %:searchText% or inward.coilNumber like %:searchText% or inward.customerBatchId like %:searchText% or " + 
					" inward.customerInvoiceNo like %:searchText%) else 1=1 end " + 
					" and case when :partyIdsFlag=true then npartyid in :partyIds else 1=1 end ", 
			nativeQuery = true)
	Page<Object[]> qirPostDispatchList(@Param("searchText") String searchText, @Param("partyIds") List<Integer> partyIds, @Param("partyIdsFlag") boolean partyIdsFlag, Pageable pageable);

	@Query(value = "SELECT ins FROM Instruction ins where ins.isDeleted is false and ins.inwardId.coilNumber = :coilNo and ins.deliveryDetails.deliveryId = :partDetailsId and " + COMPANY)
	List<Instruction> getDispatchDetails(@Param("coilNo") String coilNo, @Param("partDetailsId") Integer partDetailsId);
	
}
