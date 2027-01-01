package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.DeliveryDetails;
import com.steel.product.application.entity.Instruction;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

import javax.transaction.Transactional;

public interface DeliveryDetailsRepository extends JpaRepository<DeliveryDetails, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY_INS = " (" + CompanyFilter.ID + " = 0 or ins.company_id is null or ins.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_JPQL = " (" + CompanyFilter.ID + " = 0 or dd.companyId is null or dd.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_DC = " (" + CompanyFilter.ID + " = 0 or dc.company_id is null or dc.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_PACKET = " (" + CompanyFilter.ID + " = 0 or ins.companyId is null or ins.companyId = " + CompanyFilter.ID + ") ";

    @Query("select ins from Instruction ins where ins.deliveryDetails is not null and ins.status.statusId = 4 and " + COMPANY_PACKET)
    public List<Instruction> deliveredItems();

    @Query("select ins from Instruction ins where ins.deliveryDetails.deliveryId =:deliveryId and " + COMPANY_PACKET)
    public List<Instruction> deliveredItemsById(@Param("deliveryId") int deliveryId);

    //@Query("select dd from DeliveryDetails dd join dd.instructions ins join ins.inwardId inw where dd.isDeleted is false and ins.deliveryDetails is not null and "
    //		+ " ( inw.coilNumber like %:searchText% or inw.customerBatchId like %:searchText% or "
    //		+ " inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) and inw.party.nPartyId=:partyId group by inw, dd")
   // public Page<DeliveryDetails> findAllDeliveries(@Param("searchText") String searchText, @Param("partyId") int partyId, Pageable pageable);

    @Query("select dd from DeliveryDetails dd join dd.instructions ins join ins.inwardId inw where dd.isDeleted is false and " + COMPANY_JPQL + " and ins.deliveryDetails is not null and "
    		+ " (inw.coilNumber like %:searchText% or inw.customerBatchId like %:searchText% or inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) "
    		+ " and (:partyIds IS NULL OR inw.party.nPartyId IN :partyIds) "
    		+ " and (:locationIds IS NULL OR inw.location.locationId IN :locationIds)"
    		+ " group by inw, dd")
	public Page<DeliveryDetails> findAllDeliveries(@Param("searchText") String searchText,
			@Param("partyIds") List<Integer> partyIds, 
			 @Param("locationIds") List<Integer> locationIds, 
			 Pageable pageable);
    
    //@Query("select dd from DeliveryDetails dd join dd.instructions ins join ins.inwardId inw where dd.isDeleted is false and ins.deliveryDetails is not null and "
    //		+ " ( inw.coilNumber like %:searchText% or inw.customerBatchId like %:searchText% or "
    	//	+ " inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) group by inw, dd")
    //public Page<DeliveryDetails> findAllDeliveries(@Param("searchText") String searchText, Pageable pageable);

    @Query("select dd from DeliveryDetails dd join dd.instructions ins join ins.inwardId inw where dd.isDeleted is false and " + COMPANY_JPQL + " and ins.deliveryDetails is not null group by inw, dd")
    public List<DeliveryDetails> findAllDeliveries();
    
    @Query("select ins from Instruction ins left join fetch ins.parentInstruction inner join fetch ins.deliveryDetails dd where dd.deliveryId = :deliveryId and " + COMPANY_PACKET)
    List<Instruction> findInstructionsByDeliveryId(@Param("deliveryId")Integer deliveryId);//delete delivery

//    @Query("select sum(ins.actualWeight) from Instruction ins where ins.inwardId.inwardEntryId = :inwardId group by ins.inwardId")
    @Query("select ins.actualWeight from Instruction ins where ins.inwardId.inwardEntryId = :inwardId and ins.instructionId = :instructionId and " + COMPANY_PACKET)
    public Float findInstructionByInwardIdAndInstructionId(@Param("inwardId")Integer inwardId, @Param("instructionId")Integer instructionId);

	@Modifying
	@Transactional
	@Query("update DeliveryDetails set pdfS3Url=:url where deliveryId= :deliveryId ")
	public void updateS3DCPDF(@Param("deliveryId") Integer deliveryId, @Param("url") String url);

    @Query("select distinct dd.deliveryId, ins.inwardId.coilNumber from DeliveryDetails dd join dd.instructions ins join ins.inwardId inw "
    		+ " where dd.isDeleted is false and " + COMPANY_JPQL + " and ins.deliveryDetails is not null and dd.tallyStatus='PENDING' "
    		+ " order by dd.deliveryId desc ")
	public Page<DeliveryDetails> findAllDeliveriesForBillingNew(Pageable pageable);
    
	@Query(value="SELECT DISTINCT dc.deliveryid, inward.coilnumber\r\n" + 
			"FROM\r\n" + 
			"    product_tblinwardentry inward,\r\n" + 
			"    product_tblpartydetails party,\r\n" + 
			"    product_instruction instr,\r\n" + 
			"    product_tbl_delivery_details dc\r\n" + 
			"WHERE dc.isdeleted=0 and \r\n" + 
			"    party.npartyid = inward.npartyid\r\n" + 
			"        AND inward.inwardentryid = instr.inwardid\r\n" + 
			"        AND instr.deliveryid = dc.deliveryid and dc.tally_status='PENDING' and " + COMPANY_DC + " order by dc.deliveryid desc", nativeQuery = true)
	public List<Object[]> findAllDeliveriesForBilling(Pageable pageable);

    @Query(value="SELECT DISTINCT instructionid, dc.deliveryid, DATE_FORMAT( dc.createdon, '%d-%m-%Y') ,\r\n " + 
    		"    'DC' AS voucher_type, '' as custcode, partyname,\r\n " + 
    		"    phone1, 'Sundry Debtors' AS Under_Group,\r\n " + 
    		"    (SELECT details FROM  product_address adds WHERE adds.addressid = party.address1 limit 1) as address1, " + 
    		"    concat(' ','', address2),  '' as address3, " + 
    		"    (SELECT city FROM  product_address adds WHERE adds.addressid = party.address1 limit 1) as city, " + 
    		"    (SELECT concat('','', pincode)  FROM  product_address adds WHERE adds.addressid = party.address1 limit 1) as pincode, " + 
    		"    (SELECT state FROM  product_address adds WHERE adds.addressid = party.address1 limit 1) as state, " + 
    		"    '' AS gstno, '' AS Product_NO, " + 
    		"    case when processid=1 then 'CUTTING AND PACKING'\r\n  " + 
    		"    when processid=2 then 'SLITTING AND PACKING'  \r\n" + 
    		"    when processid=3 then 'SLIT AND CUT AND PACKING'\r\n " + 
    		"    when processid=7 then 'HANDLING AND PACKING'  \r\n" + 
    		"    when processid=8 then 'FULL HANDLING AND PACKING'  \r\n" + 
    		"    end as Product_Desc, \r\n" + 
    		"    coilnumber, customerbatchid, \r\n" + 
    		"    (select gradename from product_material_grades  grd where grd.gradeid=inward.materialgradeid) as `Material_Grade`,\r\n" + 
    		"    (select vdescription from product_tblmatdescription mat where mat.nmatid=inward.nmatid) as 'Material_Desc',\r\n" + 
    		"    (select mat.hsn_code from product_tblmatdescription mat where mat.nmatid=inward.nmatid) as 'hsn_code',\r\n " + 
    		"    fthickness,actualwidth, \r\n " + 
    		"    actuallength,'Main location' as godown, 'MT' as uom, actualweight, \r\n" + 
    		"    dc.packing_rate_id, inward.npartyid, instr.processid, inward.materialgradeid, \r\n" + 
    		"    price_details, plannednoofpieces,  \r\n" + 
    		"    (select count(ins.instructionid) from product_instruction ins where ins.inwardid=inward.inwardentryid) as 'noofPlans', part_details_id, \r\n " + 
    		"    lamination_id, party.gstnumber \r\n " + 
    		" FROM product_tblinwardentry inward, " + 
    		"    product_tblpartydetails party, " + 
    		"    product_instruction instr, " + 
    		"    product_tbl_delivery_details dc  \r\n" + 
    		" WHERE party.npartyid = inward.npartyid  " + 
    		"        AND inward.inwardentryid = instr.inwardid \r\n" + 
    		"        AND instr.deliveryid = dc.deliveryid and dc.deliveryid in (:dcIDs) and " + COMPANY_DC, nativeQuery = true)
    public List<Object[]> billingInvoiceList(@Param("dcIDs") List<Integer> dcIDs);
    
    @Modifying
   	@Transactional
   	@Query("update DeliveryDetails dc set dc.tallyStatus = 'COMPLETED', dc.tallyDate = CURRENT_TIMESTAMP where dc.deliveryId in (:dcList) and "
    		+ " (" + CompanyFilter.ID + " = 0 or dc.companyId is null or dc.companyId = " + CompanyFilter.ID + ") ")
   	public void updateTallyStatus(@Param("dcList") List<Integer> dcList);

	/**
	 * Coil wise packet count and weight of the packets mapped to a delivery (product_instruction.deliveryid).
	 * Weight = actual weight (planned weight when actual is null).
	 * Columns: 0 inwardentryid, 1 coilnumber, 2 customerbatchid, 3 no of packets, 4 total weight
	 */
	@Query(value = "SELECT inw.inwardentryid, inw.coilnumber, inw.customerbatchid, COUNT(ins.instructionid) no_of_packets, "
			+ " ROUND(SUM(IFNULL(ins.actualweight, ins.plannedweight)), 3) total_weight "
			+ " FROM product_instruction ins "
			+ " JOIN product_tblinwardentry inw ON inw.inwardentryid = ins.inwardid "
			+ " WHERE ins.deliveryid = :deliveryId AND " + COMPANY_INS + " AND IFNULL(ins.isdeleted, 0) = 0 "
			+ " GROUP BY inw.inwardentryid, inw.coilnumber, inw.customerbatchid "
			+ " ORDER BY inw.inwardentryid", nativeQuery = true)
	List<Object[]> getCoilWisePacketSummaryByDeliveryId(@Param("deliveryId") Integer deliveryId);

	/**
	 * Same as {@link #getCoilWisePacketSummaryByDeliveryId} but for the selected packets (before the DC is created).
	 */
	@Query(value = "SELECT inw.inwardentryid, inw.coilnumber, inw.customerbatchid, COUNT(ins.instructionid) no_of_packets, "
			+ " ROUND(SUM(IFNULL(ins.actualweight, ins.plannedweight)), 3) total_weight "
			+ " FROM product_instruction ins "
			+ " JOIN product_tblinwardentry inw ON inw.inwardentryid = ins.inwardid "
			+ " WHERE ins.instructionid IN (:instructionIds) AND " + COMPANY_INS + " AND IFNULL(ins.isdeleted, 0) = 0 "
			+ " GROUP BY inw.inwardentryid, inw.coilnumber, inw.customerbatchid "
			+ " ORDER BY inw.inwardentryid", nativeQuery = true)
	List<Object[]> getCoilWisePacketSummaryByInstructionIds(@Param("instructionIds") List<Integer> instructionIds);

	// ---------------- DC list (GET /delivery/list/{pageNo}/{pageSize}) ----------------
	// NOTE: the derived table is aliased "dc" (same as the first inner table alias) because Spring Data prefixes the
	// pageable sort with the first alias it finds; and there must be no "order by" in the query text, or Spring appends
	// the sort with a comma instead of "order by".

	String DC_LIST_FILTERS = ""
			// concat() instead of Spring's %:param% syntax: searchText is also used in a plain "=" comparison,
			// and Spring Data mis-binds a parameter used both ways
			+ " and (:searchText = ''"
			+ " or inw.coilnumber like concat('%', :searchText, '%') or inw.customerbatchid like concat('%', :searchText, '%')"
			+ " or inw.customerinvoiceno like concat('%', :searchText, '%') or party.partyname like concat('%', :searchText, '%')"
			+ " or dc.vehicleno like concat('%', :searchText, '%') or cast(dc.deliveryid as char) = :searchText)"
			+ " and (:partyIdsFlag = false or inw.npartyid in (:partyIds))"
			+ " and (:locationIdsFlag = false or inw.location_id in (:locationIds)) ";

	String DC_LIST_FROM = " from product_tbl_delivery_details dc"
			+ " join product_instruction ins on ins.deliveryid = dc.deliveryid"
			+ " join product_tblinwardentry inw on inw.inwardentryid = ins.inwardid"
			+ " join product_tblpartydetails party on party.npartyid = inw.npartyid"
			+ " where ifnull(dc.isdeleted, 0) = 0 and " + COMPANY_DC
			+ DC_LIST_FILTERS;

	/** DCs that have at least one packet matching the list filters (same DCs as DC_LIST_FROM, one row each). */
	String DC_HAS_MATCHING_PACKET = " from product_tbl_delivery_details dc"
			+ " where ifnull(dc.isdeleted, 0) = 0 and " + COMPANY_DC
			// NO_SEMIJOIN: otherwise MySQL materializes every delivered packet (~380k rows) before checking any DC;
			// as a per-DC check it uses the product_instruction.deliveryid index
			+ " and exists (select /*+ NO_SEMIJOIN() */ 1 from product_instruction ins"
			+ " join product_tblinwardentry inw on inw.inwardentryid = ins.inwardid"
			+ " join product_tblpartydetails party on party.npartyid = inw.npartyid"
			+ " where ins.deliveryid = dc.deliveryid"
			+ DC_LIST_FILTERS + ")";

	/**
	 * Page of DC ids when sorting by coilnumber or customerbatchid: those sort keys are built per DC with group_concat,
	 * so every matching DC has to be grouped. For deliveryid / createdon use listDeliveryIdsByDcColumns (much cheaper).
	 */
	@Query(value = "select deliveryid, coilnumber, customerbatchid, createdon from ("
			+ " select dc.deliveryid, dc.createdon,"
			+ " group_concat(distinct inw.coilnumber separator ', ') as coilnumber,"
			+ " group_concat(distinct inw.customerbatchid separator ', ') as customerbatchid"
			+ DC_LIST_FROM
			+ " group by dc.deliveryid, dc.createdon"
			+ " ) dc where 1=1 ",
		countQuery = "select count(*) " + DC_HAS_MATCHING_PACKET,
		nativeQuery = true)
	Page<Object[]> listAllDeliveryList(
			@Param("searchText") String searchText,
			@Param("partyIds") List<Integer> partyIds,
			@Param("partyIdsFlag") boolean partyIdsFlag,
			@Param("locationIds") List<Integer> locationIds,
			@Param("locationIdsFlag") boolean locationIdsFlag,
			Pageable pageable);

	/**
	 * Page of DC ids sorted by DC columns only (deliveryid, createdon): reads DCs directly and checks for a matching
	 * packet with EXISTS, so MySQL can stop after one page instead of grouping every DC.
	 * Column 0 is deliveryid (the only column the controller reads).
	 */
	@Query(value = "select dc.deliveryid, dc.createdon " + DC_HAS_MATCHING_PACKET,
		countQuery = "select count(*) " + DC_HAS_MATCHING_PACKET,
		nativeQuery = true)
	Page<Object[]> listDeliveryIdsByDcColumns(
			@Param("searchText") String searchText,
			@Param("partyIds") List<Integer> partyIds,
			@Param("partyIdsFlag") boolean partyIdsFlag,
			@Param("locationIds") List<Integer> locationIds,
			@Param("locationIdsFlag") boolean locationIdsFlag,
			Pageable pageable);

	/*
	 * DC rows for the given ids, one row per DC. Columns:
	 * 0 deliveryid, 1 vehicleno, 2 packing_rate_id, 3 lamination_id, 4 totalweight, 5 createdby, 6 updatedby, 7 createdon,
	 * 8 updatedon, 9 customerinvoiceno, 10 customerinvoicedate, 11 isdeleted, 12 partyname, 13 coilnumber, 14 customerbatchid,
	 * 15 fthickness, 16 noofpackets, 17 nmatid, 18 material description, 19 material code
	 */
	@Query(value = "select dc.deliveryid, dc.vehicleno, dc.packing_rate_id, dc.lamination_id, dc.totalweight, dc.createdby, dc.updatedby,"
			+ " dc.createdon, dc.updatedon, dc.customerInvoiceNo, dc.customerInvoiceDate, dc.isdeleted,"
			+ " min(party.partyname) as partyname,"
			+ " group_concat(distinct inw.coilnumber separator ', ') as coilnumber,"
			+ " group_concat(distinct inw.customerbatchid separator ', ') as customerbatchid,"
			+ " min(inw.fthickness) as fthickness,"
			+ " count(distinct ins.instructionid) as noofpackets,"
			+ " min(inw.nmatid) as nmatid, min(mat.vdescription) as matdesc, min(mat.material_Code) as matcode"
			+ " from product_tbl_delivery_details dc"
			+ " join product_instruction ins on ins.deliveryid = dc.deliveryid"
			+ " join product_tblinwardentry inw on inw.inwardentryid = ins.inwardid"
			+ " join product_tblpartydetails party on party.npartyid = inw.npartyid"
			+ " left join product_tblmatdescription mat on mat.nmatid = inw.nmatid"
			+ " where dc.deliveryid in (:deliveryIdList) and " + COMPANY_DC
			+ " group by dc.deliveryid, dc.vehicleno, dc.packing_rate_id, dc.lamination_id, dc.totalweight, dc.createdby, dc.updatedby,"
			+ " dc.createdon, dc.updatedon, dc.customerInvoiceNo, dc.customerInvoiceDate, dc.isdeleted", nativeQuery = true)
	List<Object[]> getDeliveryDetails(@Param("deliveryIdList") List<Integer> deliveryIdList);

}