package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.InwardEntry;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.persistence.QueryHint;
import javax.transaction.Transactional;

import java.util.List;
import java.util.Optional;

import static org.hibernate.jpa.QueryHints.HINT_FETCH_SIZE;
import static org.hibernate.jpa.QueryHints.HINT_PASS_DISTINCT_THROUGH;

@Repository
public interface InwardEntryRepository extends JpaRepository<InwardEntry, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY_P = " (" + CompanyFilter.ID + " = 0 or p.company_id is null or p.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_I = " (" + CompanyFilter.ID + " = 0 or i.company_id is null or i.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_S = " (" + CompanyFilter.ID + " = 0 or s.company_id is null or s.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_S2 = " (" + CompanyFilter.ID + " = 0 or s2.company_id is null or s2.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_JPQL = " (" + CompanyFilter.ID + " = 0 or inw.companyId is null or inw.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_INW = " (" + CompanyFilter.ID + " = 0 or inw.company_id is null or inw.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_INWARD = " (" + CompanyFilter.ID + " = 0 or inward.company_id is null or inward.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_PARENT = " (" + CompanyFilter.ID + " = 0 or parent.company_id is null or parent.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_TABLE = " (" + CompanyFilter.ID + " = 0 or product_tblinwardentry.company_id is null or product_tblinwardentry.company_id = " + CompanyFilter.ID + ") ";

	/**
	 * Loads the coil with SELECT ... FOR UPDATE, so two requests planning on the same coil
	 * run one after the other instead of overwriting each other's fpresent / available length.
	 * Must be called inside a transaction; the lock is released at commit / rollback.
	 */
	@org.springframework.data.jpa.repository.Lock(javax.persistence.LockModeType.PESSIMISTIC_WRITE)
	@Query("select inw from InwardEntry inw where inw.inwardEntryId = :inwardId and " + COMPANY_JPQL)
	Optional<InwardEntry> findByIdForUpdate(@Param("inwardId") Integer inwardId);

    @Query(nativeQuery = true, value = "select * from product_tblinwardentry where nPartyId= :partyId and " + COMPANY_TABLE + " order by dReceivedDate ")
    List<InwardEntry> getInwardEntriesByPartyId(@Param("partyId") Integer paramInteger);

    @Query("select inw from InwardEntry inw where " + COMPANY_JPQL
            + "and (inw.coilNumber like %:searchText% or inw.customerBatchId like %:searchText% or inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) "
            + "and (:partyIds IS NULL OR inw.party.nPartyId IN :partyIds) "
            + "and (:locationIds IS NULL OR inw.location.locationId IN :locationIds) ")
    Page<InwardEntry> findAllInwardList(@Param("searchText") String searchText, 
            @Param("partyIds") List<Integer> partyIds,
            @Param("locationIds") List<Integer> locationIds, 
            Pageable pageable);
    
	@Query("select inw from InwardEntry inw where " + COMPANY_JPQL + " and (inw.coilNumber like %:searchText% or "
			+ " inw.customerBatchId like %:searchText% or inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) "
			+ " and (:partyIds IS NULL OR inw.party.nPartyId IN :partyIds) "
			+ " and (:locationIds IS NULL OR inw.location.locationId IN :locationIds) ")
	Page<InwardEntry> findAll(@Param("searchText") String searchText, 
			@Param("partyIds") List<Integer> partyIds, 
			@Param("locationIds") List<Integer> locationIds, 
			Pageable pageable);

    @Query(nativeQuery = true, value = "select coalesce(sum(in_stock_weight), 0), coalesce(sum(fpresent), 0) "
            + "from product_tblinwardentry where npartyid = :partyId and " + COMPANY_TABLE)
    List<Object[]> getPartyWeightTotals(@Param("partyId") Integer partyId);

    @Query("select inw from InwardEntry inw where " + COMPANY_JPQL + " order by inwardEntryId desc")
    List<InwardEntry> findAll();

    @Query(nativeQuery = true, value = "SELECT coilNumber FROM product_tblinwardentry WHERE coilNumber = :coilNumber and " + COMPANY_TABLE + " limit 1")
    String isCoilNumberPresent(@Param("coilNumber") String paramString);

    @Query(nativeQuery = true, value = "SELECT batchnumber FROM product_tblinwardentry WHERE batchnumber = :batchnumber and " + COMPANY_TABLE + " limit 1")
    String isBatchNoPresent(@Param("batchnumber") String batchnumber);

    @Query(nativeQuery = true, value = "SELECT customerbatchid FROM product_tblinwardentry WHERE customerbatchid = :customerbatchid and " + COMPANY_TABLE + " limit 1")
    String isCustomerBatchIdPresent(@Param("customerbatchid") String customerbatchId);

    @Query("select inw from InwardEntry inw left join fetch inw.instructions ins where inw.coilNumber = :coilNumber and " + COMPANY_JPQL + " order by ins.instructionId asc")
    <T> Optional<InwardEntry> findByCoilNumber(@Param("coilNumber")String coilNumber);

    @Query("select DISTINCT(inw) from InwardEntry inw join fetch inw.party join fetch inw.material join fetch inw.materialGrade join fetch inw.instructions ins join fetch ins.deliveryDetails dd where dd is not null and " + COMPANY_JPQL +
            " and ins.instructionId in :instructionIds and" +
            " ins.status.statusId = 4 order by ins.instructionId asc")
    public List<InwardEntry> findDeliveryItemsByInstructionIds(@Param("instructionIds")List<Integer> instructionIds);

    @Query("select inw from InwardEntry inw join fetch inw.party join fetch inw.material join fetch inw.materialGrade where inw.inwardEntryId = :inwardId and " + COMPANY_JPQL)
    public Optional<InwardEntry> findById(@Param("inwardId")Integer inwardId);

    @Query("select inw from InwardEntry inw join fetch inw.party join fetch inw.material join fetch inw.materialGrade join fetch inw.instructions ins join fetch ins.childInstructions where " + COMPANY_JPQL)
    List<InwardEntry> findAllInwards();

    @Query("select distinct inw from InwardEntry inw left join fetch inw.party party left join fetch inw.material mat " +
            "left join fetch inw.materialGrade matG left join fetch inw.instructions ins left join fetch ins.packetClassification " +
            "where " + COMPANY_JPQL + " and (party.nPartyId = :partyId and inw.isDeleted is false and inw.status < 4 and inw.inStockWeight > 0 and ins.groupId is null " +
            "or ins is null) order by inw.inwardEntryId")
    @QueryHints(value = {
            @QueryHint(name = HINT_FETCH_SIZE, value = "10"),
            @QueryHint(name = HINT_PASS_DISTINCT_THROUGH,value = "false")
    })
    List<InwardEntry> findInwardByPartyId(Integer partyId);

    @Query(value="SELECT DISTINCT part.part_details_id, part.pdf_s3_url FROM product_part_details part INNER JOIN product_instruction ins ON part.id = ins.part_details_id INNER JOIN product_tblinwardentry inward ON ins.inwardid = inward.inwardentryid WHERE part.is_deleted = 0 and ins.inwardid = :inwardId and " + COMPANY_INWARD, nativeQuery = true)
    List<Object[]> getPlanPDFs(@Param("inwardId") Integer inwardId);

	@Modifying
	@Transactional
	@Query("update InwardEntry set pdfS3Url=:url where inwardEntryId= :inwardId ")
	public void updateS3InwardPDF(@Param("inwardId") Integer inwardId, @Param("url") String url);

    @Query(nativeQuery = true, value = "SELECT pdf_s3_url FROM product_tblinwardentry WHERE inwardentryid = :inwardId and " + COMPANY_TABLE)
    public String getS3URL(@Param("inwardId") Integer inwardId);

    @Query(nativeQuery = true, value = "SELECT labelpdf_s3_url FROM product_tblinwardentry WHERE inwardentryid = :inwardId and " + COMPANY_TABLE)
    public String getLabelS3URL(@Param("inwardId") Integer inwardId);
    
   // @Query(nativeQuery = true, value = "SELECT qrcode_s3_url FROM product_tblinwardentry WHERE inwardentryid = :inwardId")
   // public String getQRCodeS3URL(@Param("inwardId") Integer inwardId);
    
    @Query(nativeQuery = true, value = "SELECT qrcode_editfinish_s3_url FROM product_tblinwardentry WHERE inwardentryid = :inwardId and " + COMPANY_TABLE)
    public String getQRCodeEditFinishS3URL(@Param("inwardId") Integer inwardId);

    @Query("select distinct pd from DeliveryDetails pd join fetch pd.instructions ins join ins.inwardId inw where " + COMPANY_JPQL + " and pd.isDeleted is false and ins.inwardId.inwardEntryId= :inwardId")
    List<Object[]> getDCPDFs(@Param("inwardId") Integer inwardId);
    
    @Query("select distinct pd from DeliveryDetails pd where pd.isDeleted is false and pd.deliveryId in :dcidsList and "
    		+ " (" + CompanyFilter.ID + " = 0 or pd.companyId is null or pd.companyId = " + CompanyFilter.ID + ") ")
    List<Object[]> getDCALLPDFs( @Param("dcidsList") List<Integer> dcidsList);

	//@Query("select inw from InwardEntry inw where inw.status.statusId=2 and (inw.coilNumber like %:searchText% or inw.customerBatchId like %:searchText% or "
	//		+ " inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) and inw.party.nPartyId=:partyId order by inwardEntryId desc")
	//Page<InwardEntry> findAllWIP(@Param("searchText") String searchText, @Param("partyId") int partyId, Pageable pageable);
    
	@Query("select inw from InwardEntry inw where"
			+ " inw.status.statusId=2 and " + COMPANY_JPQL + " and (inw.coilNumber like %:searchText% or inw.customerBatchId like %:searchText% or inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) "
			+ " and (:partyIds IS NULL OR inw.party.nPartyId IN :partyIds) "
			+ " and (:locationIds IS NULL OR inw.location.locationId IN :locationIds) "
			+ "order by inwardEntryId desc")
	Page<InwardEntry> findAllWIP(@Param("searchText") String searchText, 
			@Param("partyIds") List<Integer> partyIds,
			@Param("locationIds") List<Integer> locationIds, 
			Pageable pageable);		
    
   // @Query("select inw from InwardEntry inw where inw.status.statusId=2 and (inw.coilNumber like %:searchText% or "
   // 		+ " inw.customerBatchId like %:searchText% or inw.customerInvoiceNo like %:searchText% or inw.party.partyName like %:searchText% ) "
    //		+ " order by inwardEntryId desc")
   // Page<InwardEntry> findAllWIP(@Param("searchText") String searchText, Pageable pageable);
    
    @Modifying
	@Transactional
	@Query("update InwardEntry inw set inw.status.statusId=:status where inw.inwardEntryId= :inwardId ")
	public void updateInwardStatus(@Param("inwardId") Integer inwardId, @Param("status") Integer status);
    
    public static final String GET_INWARD_DETAILS = " select min(stts) from ( "
			+ " SELECT distinct inwardentryid as inwardid, child.status as stts, "
			+ " (SELECT count(distinct inss.instructionid) cnt FROM product_instruction inss where inss.inwardid=parent.inwardentryid  and status!=4 and inss.parentgroupid=child.groupid) as siltcutcnt  "
			+ " FROM product_tblinwardentry parent, product_instruction child  "
			+ " where child.isdeleted=0 and " + COMPANY_PARENT + " and parent.inwardentryid = child.inwardid ) a  where 1=1 AND CASE WHEN siltcutcnt >0 THEN 1=2 ELSE 1=1 END and inwardid=:inwardId ";

	@Query(value = GET_INWARD_DETAILS, nativeQuery = true)
	public List<Object[]> getCoilStatus(@Param("inwardId") Integer inwardId);
	
	@Query(value = "SELECT distinct coilnumber `Coil No`,customerbatchid `Batch No`," + 
			" (select desc2.vdescription from product_tblmatdescription desc2 where desc2.nmatid=inward.nmatid) as material_desc," + 
			" (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`) AS `material_grade`," + 
			" ROUND(`fthickness`, 2) as `fthickness`, round(fquantity,2) as `net weight`, " +
			" ROUND(`grossweight`, 2) as `grossweight`, ROUND(`fwidth`, 2) as `fwidth`,ROUND(`flength`, 2) as `flength`, " +
			" DATE_FORMAT(dreceiveddate, '%d-%m-%Y') as dt, DATE_FORMAT(createdon, '%d-%m-%Y') as credt, parentcoilnumber, " +
			" (select partyname from product_tblpartydetails part where part.npartyid = inward.npartyid) as partyname,batchnumber,customerinvoiceno, " +
			" (select company_name from product_company_details where company_id=inward.company_id) compname, " +
			" (select email from product_company_details where company_id=inward.company_id) email, " +
			" CASE WHEN inward_type = 'Sheet' THEN 'FG' else 'RM' END AS inward_type " +
			" FROM product_tblinwardentry inward WHERE inwardentryid=:inwardId and " + COMPANY_INWARD, nativeQuery = true)
	List<Object[]> getQRCodeDetails(@Param("inwardId") Integer inwardId);

	@Modifying
	@Transactional
	@Query("update InwardEntry set qrcodeS3Url=:url where inwardEntryId= :inwardId ")
	public void updateQRCodeS3InwardPDF(@Param("inwardId") Integer inwardId, @Param("url") String url);

	@Modifying
	@Transactional
	@Query("update InwardEntry set qrcodeEditfinishS3Url=:url where inwardEntryId= :inwardId ")
	public void updateQRCodeEditFinish(@Param("inwardId") Integer inwardId, @Param("url") String url);

	@Modifying
	@Transactional
	@Query("update InwardEntry set labelpdfS3Url=:url where inwardEntryId= :inwardId ")
	public void updateS3InwardLabelPDF(@Param("inwardId") Integer inwardId, @Param("url") String url);

	@Query(value = "SELECT DISTINCT part.part_details_id, part.labelpdf_wip_s3_url, part.labelpdf_fg_s3_url, label_updated_time FROM product_part_details part INNER JOIN product_instruction ins ON part.id = ins.part_details_id INNER JOIN product_tblinwardentry inward ON ins.inwardid = inward.inwardentryid WHERE ins.inwardid = :inwardId and " + COMPANY_INWARD, nativeQuery = true)
	public List<Object[]> getLabels(@Param("inwardId") Integer inwardId);
	
	/*
	 * End user tag wise packets (partywiselist, loginType ENDUSER). Columns:
	 * 0 coilnumber, 1 customerbatchid, 2 material_desc, 3 material_grade, 4 fthickness, 5 fwidth, 6 flength,
	 * 7 classification_tag, 8 enduser_tag_name, 9 statusname (inward status), 10 packet_status, 11 createdby (user name),
	 * 12 inwardentryid, 13 createdon.
	 * Pageable sort is applied on the outer columns. The derived table has the same alias as the first inner table
	 * ("inward") because Spring Data prefixes the sort with the first alias it finds; no scalar sub-selects / "order by"
	 * may appear in the query text for the same reason.
	 */
	@Query(value = "select coilnumber, customerbatchid, material_desc, material_grade, fthickness, fwidth, flength, classification_tag,"
			+ " enduser_tag_name, statusname, packet_status, createdby, inwardentryid, createdon from ("
			+ " select inward.inwardentryid, inward.createdon, inward.coilnumber, inward.customerbatchid, mate.vdescription as material_desc,"
			+ " grade.gradename as material_grade, inward.fthickness, inward.fwidth, inward.flength,"
			+ " cls.classification_name as classification_tag, tag.tag_name as enduser_tag_name,"
			+ " inwstts.statusname as statusname, pktstts.statusname as packet_status, usr.user_name as createdby"
			+ " from product_tblinwardentry inward"
			+ " join product_instruction instr on instr.inwardid = inward.inwardentryid"
			+ " left join product_tblmatdescription mate on mate.nmatid = inward.nmatid"
			+ " left join product_material_grades grade on grade.gradeid = inward.materialgradeid"
			+ " left join product_packet_classification cls on cls.classification_id = instr.packet_classification_id"
			+ " left join product_enduser_tags tag on tag.tag_id = instr.enduser_tag_id"
			+ " left join product_status inwstts on inwstts.statusid = inward.vstatus"
			+ " left join product_status pktstts on pktstts.statusid = instr.status"
			+ " left join admin_user usr on usr.user_id = inward.createdby"
			+ " where instr.enduser_tag_id = :endUserTagId and " + COMPANY_INWARD
			+ " ) inward where 1=1 ",
		countQuery = "select count(instr.instructionid) from product_tblinwardentry inward"
			+ " join product_instruction instr on instr.inwardid = inward.inwardentryid"
			+ " where instr.enduser_tag_id = :endUserTagId and " + COMPANY_INWARD,
		nativeQuery = true)
	Page<Object[]> findAllEndUserTagWiseData(@Param("endUserTagId") Integer endUserTagId, Pageable pageable);

	/*
	 * Party wise register / inward list page (partywiselist, inwardlist): page of inward ids + sortable columns. Columns:
	 * 0 inwardentryid, 1 coilnumber, 2 customerbatchid, 3 statusname, 4 fthickness, 5 fwidth, 6 flength,
	 * 7 in_stock_weight, 8 matdesc, 9 noofpieces, 10 netweight (fquantity), 11 endusername (inward's end user tag),
	 * 12 createdon.
	 * Derived table aliased "inw" = first inner alias (see note on findAllEndUserTagWiseData).
	 */
	String PARTYWISE_FROM = " from product_tblinwardentry inw"
			+ " join product_tblpartydetails party on party.npartyid = inw.npartyid"
			+ " left join product_tblmatdescription mat on mat.nmatid = inw.nmatid"
			+ " left join product_status stts on stts.statusid = inw.vstatus"
			+ " left join product_enduser_tags eut on eut.tag_id = inw.enduser_tag_id"
			+ " where ifnull(inw.isdeleted, 0) = 0 and " + COMPANY_INW
			+ " and (:searchText = '' or inw.coilnumber like concat('%', :searchText, '%') or inw.customerbatchid like concat('%', :searchText, '%')"
			+ " or inw.customerinvoiceno like concat('%', :searchText, '%') or party.partyname like concat('%', :searchText, '%')"
			+ " or mat.vdescription like concat('%', :searchText, '%'))"
			+ " and (:partyIdsFlag = false or inw.npartyid in (:partyIds))"
			+ " and (:locationIdsFlag = false or inw.location_id in (:locationIds))"
			+ " and (case when :status > 0 then inw.vstatus = :status else 1=1 end)"
			+ " and (case when :materialFilterValue > 0 then inw.nmatid = :materialFilterValue else 1=1 end)"
			+ " and (case when :gradeFilterValue > 0 then inw.materialgradeid = :gradeFilterValue else 1=1 end)"
			+ " and (case when :thicknessMinValue > 0 then inw.fthickness between :thicknessMinValue and :thicknessMaxValue else 1=1 end)"
			+ " and (case when :lengthMinValue > 0 then inw.flength between :lengthMinValue and :lengthMaxValue else 1=1 end)"
			+ " and (case when :widthMinValue > 0 then inw.fwidth between :widthMinValue and :widthMaxValue else 1=1 end)"
			+ " and (case when :ageingMinValue > 0 then DATEDIFF(curdate(), date_format(inw.dreceiveddate, '%Y-%m-%d')) between :ageingMinValue and :ageingMaxValue else 1=1 end)"
			+ " and (case when :scInwardIdFilter is not null and LENGTH(:scInwardIdFilter) > 0 then inw.customerbatchid = :scInwardIdFilter else 1=1 end)"
			+ " and (case when :batchNoFilter is not null and LENGTH(:batchNoFilter) > 0 then inw.coilnumber = :batchNoFilter else 1=1 end) ";

	@Query(value = "select inwardentryid, coilnumber, customerbatchid, statusname, fthickness, fwidth, flength, in_stock_weight, matdesc, noofpieces,"
			+ " netweight, endusername, createdon from ("
			+ " select inw.inwardentryid, inw.coilnumber, inw.customerbatchid, stts.statusname, inw.fthickness, inw.fwidth, inw.flength,"
			+ " inw.in_stock_weight, mat.vdescription as matdesc, inw.noofpieces, inw.fquantity as netweight, eut.tag_name as endusername,"
			+ " inw.createdon"
			+ PARTYWISE_FROM
			+ " ) inw where 1=1 ",
		countQuery = "select count(*) " + PARTYWISE_FROM,
		nativeQuery = true)
	Page<Object[]> listAllLocationWiseInwards(
			@Param("searchText") String searchText,
			@Param("status") int status,
			@Param("partyIds") List<Integer> partyIds,
			@Param("partyIdsFlag") boolean partyIdsFlag,
			@Param("locationIds") List<Integer> locationIds,
			@Param("locationIdsFlag") boolean locationIdsFlag,
			@Param("materialFilterValue") int materialFilterValue,
			@Param("gradeFilterValue") int gradeFilterValue,
			@Param("thicknessMinValue") float thicknessMinValue,
			@Param("thicknessMaxValue") float thicknessMaxValue,
			@Param("lengthMinValue") float lengthMinValue,
			@Param("lengthMaxValue") float lengthMaxValue,
			@Param("widthMinValue") float widthMinValue,
			@Param("widthMaxValue") float widthMaxValue,
			@Param("ageingMinValue") int ageingMinValue,
			@Param("ageingMaxValue") int ageingMaxValue,
			@Param("scInwardIdFilter") String scInwardIdFilter,
			@Param("batchNoFilter") String batchNoFilter,
			Pageable pageable);

	/*
	 * Party wise register details for a page of inward ids: one row per (inward, non-deleted packet); inwards without
	 * packets come back once with null packet columns. Slit & cut parent group packets (groupid referenced as parentgroupid
	 * by another packet of the inward with status != 4) are left out. Kept in the page order. Columns:
	 * 0 inwardentryid, 1 coilnumber, 2 customerbatchid, 3 coilage, 4 npartyid, 5 partyname, 6 inwardstatus, 7 material desc,
	 * 8 gradename, 9 fthickness, 10 fwidth, 11 flength, 12 fquantity, 13 fpresent, 14 in_stock_weight, 15 grossweight,
	 * 16 noofpieces, 17 customerinvoiceno, 18 dreceiveddate, 19 createdon, 20 createdby,
	 * 21 instructionid, 22 plannedlength, 23 plannedwidth, 24 plannedweight, 25 plannednoofpieces, 26 actuallength,
	 * 27 actualwidth, 28 actualweight, 29 actualnoofpieces, 30 instructiondate, 31 packet status, 32 processname,
	 * 33 classification_name, 34 enduser tag_name (packet), 35 remarks, 36 inward end user tag name,
	 * 37 inward_type, 38 location_id, 39 location_name, 40 is_slit_and_cut (packet)
	 */
	@Query(value = "select parent.inwardentryid, parent.coilnumber, parent.customerbatchid,"
			+ " DATEDIFF(curdate(), date_format(parent.dreceiveddate, '%Y-%m-%d')) as coilage,"
			+ " party.npartyid, party.partyname, inwstts.statusname as inwardstatus, mat.vdescription, grade.gradename,"
			+ " parent.fthickness, parent.fwidth, parent.flength, parent.fquantity, parent.fpresent, parent.in_stock_weight, parent.grossweight,"
			+ " parent.noofpieces, parent.customerinvoiceno, parent.dreceiveddate, parent.createdon, parent.createdby,"
			+ " child.instructionid, child.plannedlength, child.plannedwidth, child.plannedweight, child.plannednoofpieces,"
			+ " child.actuallength, child.actualwidth, child.actualweight, child.actualnoofpieces, child.instructiondate,"
			+ " pktstts.statusname as packetstatus, proc.processname, cls.classification_name, tag.tag_name, child.remarks,"
			+ " inwtag.tag_name as inward_enduser, parent.inward_type, parent.location_id, loc.location_name, child.is_slit_and_cut"
			+ " from product_tblinwardentry parent"
			+ " left join product_enduser_tags inwtag on inwtag.tag_id = parent.enduser_tag_id"
			+ " left join location_master loc on loc.location_id = parent.location_id"
			+ " join product_tblpartydetails party on party.npartyid = parent.npartyid"
			+ " left join product_tblmatdescription mat on mat.nmatid = parent.nmatid"
			+ " left join product_material_grades grade on grade.gradeid = parent.materialgradeid"
			+ " left join product_status inwstts on inwstts.statusid = parent.vstatus"
			+ " left join product_instruction child on child.inwardid = parent.inwardentryid and ifnull(child.isdeleted, 0) = 0"
			+ " and not exists (select 1 from product_instruction inss where inss.inwardid = parent.inwardentryid and inss.parentgroupid = child.groupid)"
			+ " left join product_status pktstts on pktstts.statusid = child.status"
			+ " left join product_process proc on proc.processid = child.processid"
			+ " left join product_packet_classification cls on cls.classification_id = child.packet_classification_id"
			+ " left join product_enduser_tags tag on tag.tag_id = child.enduser_tag_id"
			+ " where parent.inwardentryid in (:inwardIdList) and " + COMPANY_PARENT
			+ " order by field(parent.inwardentryid, :inwardIdList), child.instructionid", nativeQuery = true)
	List<Object[]> partyWiseListDetails(@Param("inwardIdList") List<Integer> inwardIdList);

	@Modifying
	@Transactional
	@Query("update InwardEntry set coilSeq=:coilseq where inwardEntryId= :inwardId ")
	public void updateStockTrasferSeq(@Param("inwardId") Integer inwardId, @Param("coilseq") Integer coilseq);

	@Query("select inw from InwardEntry inw where inw.deliveryId= :deliveryId and " + COMPANY_JPQL)
	public List<InwardEntry> findInwardByDeliveryId(@Param("deliveryId") Integer deliveryId);

	// ---------------- WIP list (POST /wiplist) ----------------

	String WIP_INWARD_SELECT = "select inwardentryid, coilnumber, coilage, fthickness, flength, fwidth, material, gradename, partyname, customerbatchid from ("
			+ " select distinct inw.inwardentryid, inw.coilnumber, DATEDIFF(curdate(), date_format(inw.dreceiveddate, '%Y-%m-%d')) coilage,"
			+ " inw.fthickness, inw.flength, inw.fwidth, party.partyname, inw.customerbatchid,"
			+ " mat.vdescription as material, grade.gradename as gradename ";

	String WIP_INWARD_FROM = " from product_tblinwardentry inw"
			+ " join product_instruction ins on ins.inwardid = inw.inwardentryid and ins.status = 2 and ins.isdeleted = 0"
			+ " join product_tblpartydetails party on party.npartyid = inw.npartyid"
			+ " left join product_tblmatdescription mat on mat.nmatid = inw.nmatid"
			+ " left join product_material_grades grade on grade.gradeid = inw.materialgradeid"
			+ " where inw.isdeleted = 0 and " + COMPANY_INW
			+ " and (:partyIdsFlag = false or inw.npartyid in (:partyIds))"
			+ " and (:locationIdsFlag = false or inw.location_id in (:locationIds)) "
			// same rule as the packet query (WIP_PACKET_NOT_SPLIT): a packet slit/cut further is not WIP. Without it,
			// inwards whose open packets are all split were paged and counted but then showed nothing (short pages).
			+ " and not exists (select 1 from product_instruction x"
			+ " where x.inwardid = inw.inwardentryid and x.parentgroupid = ins.groupid and x.status != 4) ";

	@Query(value = WIP_INWARD_SELECT + WIP_INWARD_FROM
			+ " and (case when :materialFilterValue > 0 then inw.nmatid = :materialFilterValue else 1=1 end)"
			+ " and (case when :gradeFilterValue > 0 then inw.materialgradeid = :gradeFilterValue else 1=1 end)"
			+ " and (case when :thicknessMinValue > 0 then inw.fthickness between :thicknessMinValue and :thicknessMaxValue else 1=1 end)"
			+ " and (case when :lengthMinValue > 0 then inw.flength between :lengthMinValue and :lengthMaxValue else 1=1 end)"
			+ " and (case when :widthMinValue > 0 then inw.fwidth between :widthMinValue and :widthMaxValue else 1=1 end)"
			+ " and (case when :ageingMinValue > 0 then DATEDIFF(curdate(), date_format(inw.dreceiveddate, '%Y-%m-%d')) between :ageingMinValue and :ageingMaxValue else 1=1 end)"
			+ " and (case when :scInwardIdFilter is not null and LENGTH(:scInwardIdFilter) > 0 then inw.customerbatchid = :scInwardIdFilter else 1=1 end)"
			+ " and (case when :batchNoFilter is not null and LENGTH(:batchNoFilter) > 0 then inw.coilnumber = :batchNoFilter else 1=1 end)"
			+ " and (inw.coilnumber like %:searchText% or inw.customerbatchid like %:searchText% or mat.vdescription like %:searchText%"
			+ " or inw.customerinvoiceno like %:searchText% or party.partyname like %:searchText%)"
			+ " ) inw where 1=1 ",
		countQuery = "select count(distinct inw.inwardentryid) " + WIP_INWARD_FROM
			+ " and (case when :materialFilterValue > 0 then inw.nmatid = :materialFilterValue else 1=1 end)"
			+ " and (case when :gradeFilterValue > 0 then inw.materialgradeid = :gradeFilterValue else 1=1 end)"
			+ " and (case when :thicknessMinValue > 0 then inw.fthickness between :thicknessMinValue and :thicknessMaxValue else 1=1 end)"
			+ " and (case when :lengthMinValue > 0 then inw.flength between :lengthMinValue and :lengthMaxValue else 1=1 end)"
			+ " and (case when :widthMinValue > 0 then inw.fwidth between :widthMinValue and :widthMaxValue else 1=1 end)"
			+ " and (case when :ageingMinValue > 0 then DATEDIFF(curdate(), date_format(inw.dreceiveddate, '%Y-%m-%d')) between :ageingMinValue and :ageingMaxValue else 1=1 end)"
			+ " and (case when :scInwardIdFilter is not null and LENGTH(:scInwardIdFilter) > 0 then inw.customerbatchid = :scInwardIdFilter else 1=1 end)"
			+ " and (case when :batchNoFilter is not null and LENGTH(:batchNoFilter) > 0 then inw.coilnumber = :batchNoFilter else 1=1 end)"
			+ " and (inw.coilnumber like %:searchText% or inw.customerbatchid like %:searchText% or mat.vdescription like %:searchText%"
			+ " or inw.customerinvoiceno like %:searchText% or party.partyname like %:searchText%)",
		nativeQuery = true)
	Page<Object[]> listWIPInwards(
			@Param("searchText") String searchText,
			@Param("partyIds") List<Integer> partyIds,
			@Param("partyIdsFlag") boolean partyIdsFlag,
			@Param("locationIds") List<Integer> locationIds,
			@Param("locationIdsFlag") boolean locationIdsFlag,
			@Param("materialFilterValue") int materialFilterValue,
			@Param("gradeFilterValue") int gradeFilterValue,
			@Param("thicknessMinValue") float thicknessMinValue,
			@Param("thicknessMaxValue") float thicknessMaxValue,
			@Param("lengthMinValue") float lengthMinValue,
			@Param("lengthMaxValue") float lengthMaxValue,
			@Param("widthMinValue") float widthMinValue,
			@Param("widthMaxValue") float widthMaxValue,
			@Param("ageingMinValue") int ageingMinValue,
			@Param("ageingMaxValue") int ageingMaxValue,
			@Param("scInwardIdFilter") String scInwardIdFilter,
			@Param("batchNoFilter") String batchNoFilter,
			Pageable pageable);

	/** WIP inwards for a plan (instruction) id search. */
	@Query(value = WIP_INWARD_SELECT + WIP_INWARD_FROM
			+ " and (case when :status > 0 then inw.vstatus = :status else 1=1 end)"
			+ " and ins.instructionid = :searchText"
			+ " ) inw where 1=1 ",
		countQuery = "select count(distinct inw.inwardentryid) " + WIP_INWARD_FROM
			+ " and (case when :status > 0 then inw.vstatus = :status else 1=1 end)"
			+ " and ins.instructionid = :searchText",
		nativeQuery = true)
	Page<Object[]> wipInwardIdListPlanId(
			@Param("searchText") String searchText,
			@Param("status") int status,
			@Param("partyIds") List<Integer> partyIds,
			@Param("partyIdsFlag") boolean partyIdsFlag,
			@Param("locationIds") List<Integer> locationIds,
			@Param("locationIdsFlag") boolean locationIdsFlag,
			Pageable pageable);

	/*
	 * WIP packet rows. Column order (used by InwardEntryController.wiplist):
	 * 0 instructionid, 1 inwardentryid, 2 coilnumber, 3 customerbatchid, 4 coilage, 5 partyname, 6 inwardstatus,
	 * 7 material, 8 gradename, 9 subgradename, 10 mm_id, 11 flength, 12 fthickness, 13 fwidth, 14 fpresent, 15 grossweight,
	 * 16 actuallength, 17 actualnoofpieces, 18 actualweight, 19 actualwidth, 20 createdon, 21 instructiondate, 22 plannedlength,
	 * 23 plannednoofpieces, 24 plannedweight, 25 plannedwidth, 26 additional_weight, 27 classification_tag,
	 * 28 enduser_tag_name, 29 packetstatus, 30 processname, 31 sono, 32 createdby, 33 wipqty (always null here:
	 * filled in by the controller via getWipQtyByCoilNumbers, so the heavy stock_summary_report_vw is read once
	 * for the page's coils instead of once per packet row).
	 * Aspen has no sub grade / additional weight / sales order, so those are returned empty.
	 * All lookup tables are joined on their primary keys, so the joins add no duplicate rows.
	 * Packets that have been slit / cut further (an active instruction whose parentgroupid is this packet's
	 * groupid) are excluded with NOT EXISTS, the same rule as the old "siltcutcnt > 0" filter.
	 */
	String WIP_PACKET_SELECT = "select child.instructionid, parent.inwardentryid, parent.coilnumber, parent.customerbatchid,"
			+ " DATEDIFF(curdate(), date_format(parent.dreceiveddate, '%Y-%m-%d')) as coilage,"
			+ " party.partyname, pstts.statusname as inwardstatus, mat.vdescription as material, grade.gradename as gradename,"
			+ " CAST(NULL AS CHAR) as subgradename, mat.material_Code as mm_id,"
			+ " parent.flength, parent.fthickness, parent.fwidth, parent.fpresent, parent.grossweight,"
			+ " child.actuallength, child.actualnoofpieces, child.actualweight, child.actualwidth, child.createdon,"
			+ " child.instructiondate, child.plannedlength, child.plannednoofpieces, child.plannedweight, child.plannedwidth,"
			+ " CAST(NULL AS DECIMAL(15,3)) as additional_weight,"
			+ " pc.classification_name as classification_tag, et.tag_name as enduser_tag_name,"
			+ " cstts.statusname as packetstatus, process.processname as processname,"
			+ " ' ' as sono, parent.createdby, CAST(NULL AS CHAR) as wipqty"
			+ " from product_tblinwardentry parent"
			+ " join product_tblpartydetails party on party.npartyid = parent.npartyid"
			+ " left join product_tblmatdescription mat on mat.nmatid = parent.nmatid"
			+ " left join product_material_grades grade on grade.gradeid = parent.materialgradeid"
			+ " left join product_status pstts on pstts.statusid = parent.vstatus ";

	String WIP_PACKET_LOOKUPS = " left join product_packet_classification pc on pc.classification_id = child.packet_classification_id"
			+ " left join product_enduser_tags et on et.tag_id = child.enduser_tag_id"
			+ " left join product_status cstts on cstts.statusid = child.status"
			+ " left join product_process process on process.processid = child.processid ";

	String WIP_PACKET_NOT_SPLIT = " and not exists (select 1 from product_instruction a"
			+ " where a.inwardid = parent.inwardentryid and a.parentgroupid = child.groupid and a.status != 4) ";

	@Query(value = WIP_PACKET_SELECT
			+ " left join product_instruction child on child.inwardid = parent.inwardentryid and child.status = 2 and child.isdeleted = 0"
			+ WIP_PACKET_LOOKUPS
			+ " where parent.isdeleted = 0 and " + COMPANY_PARENT
			+ " and parent.inwardentryid in (:inwardIdList)"
			+ WIP_PACKET_NOT_SPLIT
			+ " order by FIELD(parent.inwardentryid, :inwardIdList), child.instructionid", nativeQuery = true)
	List<Object[]> wipListNewQuery(@Param("inwardIdList") List<Integer> inwardIdList);

	@Query(value = WIP_PACKET_SELECT
			+ " join product_instruction child on child.inwardid = parent.inwardentryid and child.status = 2 and child.isdeleted = 0"
			+ WIP_PACKET_LOOKUPS
			+ " where parent.isdeleted = 0 and " + COMPANY_PARENT
			+ " and child.instructionid = :planId"
			+ WIP_PACKET_NOT_SPLIT, nativeQuery = true)
	List<Object[]> wipListNewQueryWithPlanId(@Param("planId") String planId);

	/*
	 * Same value as stock_summary_report_vw.wipqty, worked out from the base tables for just the given coils.
	 * (The view builds wip_report_vw for every coil, which takes ~7-8 s.)
	 *
	 * The view's rule, step by step:
	 *  - coil -> customer batch: the stock_report_vw row, i.e. an inward with vstatus != 4 and a non-empty coil number.
	 *  - wipqty = SUM(wip_report_vw.wip_weight) for that customer batch, where wip_report_vw has
	 *      a) one row per open packet (status 2, not deleted, not slit/cut further) with wip_weight 0, and
	 *      b) one row per inward in that batch with vstatus = 2, with wip_weight = ROUND(W / 1000, 3), where W is the sum
	 *         of plannedweight of open packets of all inwards with that inward's coil number (NULL when there are none).
	 *  - So the result is the sum of the (b) values; when that is NULL it is 0 if any (a) row exists, else NULL.
	 * A packet is "slit/cut further" when an instruction of the same inward with status != 4 has parentgroupid = its groupid.
	 */
	@Query(value = "select s.coilnumber,"
			+ " case"
			+ "   when b.wipqty is not null then b.wipqty"
			+ "   when exists (select 1 from product_tblinwardentry p"
			+ "       join product_instruction c on c.inwardid = p.inwardentryid and c.status = 2 and c.isdeleted = 0"
			+ "       where p.customerbatchid = s.customerbatchid and " + COMPANY_P
			+ "       and not exists (select 1 from product_instruction x"
			+ "           where x.inwardid = p.inwardentryid and x.parentgroupid = c.groupid and x.status != 4)) then 0"
			+ "   else null"
			+ " end as wipqty"
			+ " from product_tblinwardentry s"
			+ " left join ("
			+ "   select i.customerbatchid, sum(round(("
			+ "       select sum(c.plannedweight) from product_tblinwardentry p"
			+ "       join product_instruction c on c.inwardid = p.inwardentryid and c.status = 2 and c.isdeleted = 0"
			+ "       where p.coilnumber = i.coilnumber and " + COMPANY_P
			+ "       and not exists (select 1 from product_instruction x"
			+ "           where x.inwardid = p.inwardentryid and x.parentgroupid = c.groupid and x.status != 4)"
			+ "     ) / 1000, 3)) as wipqty"
			+ "   from product_tblinwardentry i"
			+ "   where i.vstatus = 2 and " + COMPANY_I + " and i.customerbatchid in ("
			+ "       select s2.customerbatchid from product_tblinwardentry s2"
			+ "       where s2.coilnumber in (:coilNumbers) and s2.vstatus != 4 and " + COMPANY_S2 + ")"
			+ "   group by i.customerbatchid"
			+ " ) b on b.customerbatchid = s.customerbatchid"
			+ " where s.coilnumber in (:coilNumbers) and s.vstatus != 4 and s.coilnumber <> '' and " + COMPANY_S, nativeQuery = true)
	List<Object[]> wipQtyByCoilNumbers(@Param("coilNumbers") List<String> coilNumbers);

}
