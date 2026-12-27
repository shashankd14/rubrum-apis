package com.steel.product.application.dao;

import com.steel.product.application.entity.Instruction;
import com.steel.product.application.entity.InwardEntry;
import com.steel.product.application.entity.Status;
import com.steel.product.application.mapper.TotalLengthAndWeight;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.transaction.Transactional;
import java.util.List;
import java.util.Optional;

@Repository
public interface InstructionRepository extends JpaRepository<Instruction, Integer> {
	
	@Modifying
	@Transactional
	@Query("update Instruction set deliveryId =:deliveryId, remarks =:remarks, status=4 where instructionId =:instructionId")
	public void updateInstructionWithDeliveryRemarks(@Param("instructionId") int instructionId,
			@Param("deliveryId") int deliveryId, @Param("remarks") String remarks);

    /**
     * FG (cut-to-length) inventory adjustment header rows - same idea as {@link #prepareInvAdjustmentRequest}:
     * one row per toSku (packet mmid, falling back to the coil mm_id), weights already in MT.
     * Columns: 0 date (yyyy-MM-dd), 1 toSku mmid, 2 total weight (MT), 3 ware_house_id, 4 branch_id,
     * 5 existing fg_reference_id, 6 lowest instructionid
     */
    @Query(value = "SELECT DATE_FORMAT(MIN(COALESCE(ins.finished_date, NOW())), '%Y-%m-%d') dt, "
            + " COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id) to_sku, "
            + " ROUND(SUM(ins.actualweight) / 1000, 3) total_mt, "
            + " (SELECT wh.ware_house_id FROM jsw_warehouse_master wh WHERE wh.party_id = inw.npartyid LIMIT 1) ware_house_id, "
            + " (SELECT wh.branch_id FROM jsw_warehouse_master wh WHERE wh.party_id = inw.npartyid LIMIT 1) branch_id, "
            + " MAX(ins.fg_reference_id) fg_reference_id, MIN(ins.instructionid) min_id "
            + " FROM product_instruction ins "
            + " JOIN product_tblinwardentry inw ON inw.inwardentryid = :inwardId "
            + " WHERE ins.instructionid IN (:instructionIds) AND ins.actualweight IS NOT NULL "
            + " GROUP BY COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id), inw.npartyid "
            + " ORDER BY MIN(ins.instructionid)", nativeQuery = true)
    List<Object[]> prepareFgInvAdjustmentRequest(@Param("inwardId") Integer inwardId,
            @Param("instructionIds") List<Integer> instructionIds);

    /**
     * FG fromSku rows for one toSku - same idea as {@link #prepareInvAdjustmentFrom}: the coil SKU/batch consumed.
     * Columns: 0 weight (MT), 1 coil mm_id, 2 coilnumber, 3 batch_id
     */
    @Query(value = "SELECT ROUND(SUM(ins.actualweight) / 1000, 3) weight_mt, inw.mm_id, inw.coilnumber, inw.batch_id "
            + " FROM product_instruction ins "
            + " JOIN product_tblinwardentry inw ON inw.inwardentryid = :inwardId "
            + " WHERE ins.instructionid IN (:instructionIds) AND ins.actualweight IS NOT NULL "
            + " AND COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id) = :mmid "
            + " GROUP BY inw.mm_id, inw.coilnumber, inw.batch_id", nativeQuery = true)
    List<Object[]> prepareFgInvAdjustmentFrom(@Param("inwardId") Integer inwardId,
            @Param("instructionIds") List<Integer> instructionIds, @Param("mmid") String mmid);

    /**
     * FGtoFG fromSku rows for one toSku: the SKU comes from the packet (product_instruction.mmid,
     * falling back to the coil mm_id) instead of the coil. Same columns as {@link #prepareFgInvAdjustmentFrom}:
     * 0 weight (MT), 1 packet mmid, 2 coilnumber, 3 batch_id
     */
    @Query(value = "SELECT ROUND(SUM(ins.actualweight) / 1000, 3) weight_mt, "
            + " COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id) from_sku, inw.coilnumber, inw.batch_id "
            + " FROM product_instruction ins "
            + " JOIN product_tblinwardentry inw ON inw.inwardentryid = :inwardId "
            + " WHERE ins.instructionid IN (:instructionIds) AND ins.actualweight IS NOT NULL "
            + " AND COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id) = :mmid "
            + " GROUP BY COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id), inw.coilnumber, inw.batch_id", nativeQuery = true)
    List<Object[]> prepareFgInvAdjustmentFromInstruction(@Param("inwardId") Integer inwardId,
            @Param("instructionIds") List<Integer> instructionIds, @Param("mmid") String mmid);

    /**
     * FGtoWIP (cancel finish) header rows: like {@link #prepareFgInvAdjustmentRequest} but weighed with
     * fg_reversal_weight, because the cancel has already overwritten actualweight.
     * Columns: 0-6 same as {@link #prepareFgInvAdjustmentRequest}, 7 coil mm_id, 8 coilnumber, 9 batch_id,
     * 10 number of packets without a reversal weight
     */
    @Query(value = "SELECT DATE_FORMAT(MIN(COALESCE(ins.finished_date, NOW())), '%Y-%m-%d') dt, "
            + " COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id) packet_sku, "
            + " ROUND(SUM(ins.fg_reversal_weight) / 1000, 3) total_mt, "
            + " (SELECT wh.ware_house_id FROM jsw_warehouse_master wh WHERE wh.party_id = inw.npartyid LIMIT 1) ware_house_id, "
            + " (SELECT wh.branch_id FROM jsw_warehouse_master wh WHERE wh.party_id = inw.npartyid LIMIT 1) branch_id, "
            + " MAX(ins.fg_reference_id) fg_reference_id, MIN(ins.instructionid) min_id, "
            + " inw.mm_id coil_sku, inw.coilnumber, inw.batch_id, "
            + " SUM(CASE WHEN COALESCE(ins.fg_reversal_weight, 0) <= 0 THEN 1 ELSE 0 END) missing_weight "
            + " FROM product_instruction ins "
            + " JOIN product_tblinwardentry inw ON inw.inwardentryid = :inwardId "
            + " WHERE ins.instructionid IN (:instructionIds) "
            + " GROUP BY COALESCE(NULLIF(TRIM(ins.mmid), ''), inw.mm_id), inw.npartyid, inw.mm_id, inw.coilnumber, inw.batch_id "
            + " ORDER BY MIN(ins.instructionid)", nativeQuery = true)
    List<Object[]> prepareFgReversalRequest(@Param("inwardId") Integer inwardId,
            @Param("instructionIds") List<Integer> instructionIds);

    /** Stores the FG reference + send status on the packets of a cut (like updateZohoSyncRemarks for a DC). */
    @Modifying
    @Transactional
    @Query(value = "UPDATE product_instruction SET fg_reference_id = :fgReferenceId, fg_inv_stts = :fgInvStts, fg_inv_response = :fgInvResponse WHERE instructionid IN (:instructionIds)", nativeQuery = true)
    int updateFgReferenceAndStatus(@Param("instructionIds") List<Integer> instructionIds,
            @Param("fgReferenceId") String fgReferenceId, @Param("fgInvStts") String fgInvStts,
            @Param("fgInvResponse") String fgInvResponse);

    /** FGtoWIP accepted by WMS: the packets are no longer FG, so drop the old FG reference, status and response. */
    @Modifying
    @Transactional
    @Query(value = "UPDATE product_instruction SET fg_reference_id = NULL, fg_inv_stts = NULL, fg_inv_response = NULL WHERE instructionid IN (:instructionIds)", nativeQuery = true)
    int clearFgReferenceAndStatus(@Param("instructionIds") List<Integer> instructionIds);

    @Query(" from Instruction order by instructionId desc")
    public List<Instruction> getAll();

    @Query(" from Instruction where processId !=7")
    public List<Instruction> getAllWIP();

    @Query(" from Instruction where status = 2")
    public List<Instruction> getAllWIPList();

    @Query("select i from Instruction i where i.groupId = :groupId")
    List<Instruction> findByGroupId(@Param("groupId") Integer groupId);

    @Query("select i from Instruction i where i.parentGroupId = :parentGroupId")
    List<Instruction> findByParentGroupId(@Param("parentGroupId") Integer parentGroupId);

    @Query("select i from Instruction i where i.parentInstruction.instructionId = :parentInstructionId")
    List<Instruction> findByParentInstructionId(@Param("parentInstructionId") Integer parentInstructionId);

    List<Instruction> findInstructionsByInstructionIdInAndStatusNot(List<Integer> instructionIds, Status status);

    @Query("select ins from Instruction ins left join fetch ins.inwardId where ins.instructionId = :instructionId")
    Optional<Instruction> findInstructionById(@Param("instructionId") Integer instructionId);

    @Query("select ins from Instruction ins left join fetch ins.inwardId left join fetch ins.parentInstruction where ins.instructionId in :instructionIds and ins.status.statusId = :statusId")
    List<Instruction> findAllByInstructionIdInAndStatus(@Param("instructionIds") List<Integer> instructionIds, @Param("statusId") Integer statusId);

    @Query("select ins from Instruction ins join fetch ins.deliveryDetails dd where ins.instructionId in :instructionIds")
    List<Instruction> findInstructionsWithDeliveryDetails(@Param("instructionIds") List<Integer> instructionIds);

    @Query("select ins from Instruction ins join fetch ins.partDetails dd where ins.instructionId in :instructionIds")
    List<Instruction> findInstructionsWithPartDetails(@Param("instructionIds") List<Integer> instructionIds);

    @Query("select ins from Instruction ins join fetch ins.inwardId inw join fetch inw.party join fetch inw.material join fetch inw.materialGrade" +
            " where inw.inwardEntryId = :inwardId and (ins.groupId is not null or ins.parentGroupId is not null)")
    List<Instruction> findSlitAndCutInstructionByInwardId(@Param("inwardId") Integer inwardId);

    @Query("select ins from Instruction ins join fetch ins.inwardId inw where inw.inwardEntryId = :inwardId and ins.groupId >0 ")
    List<Instruction> findSlitAndCutInstructionByInwardId1(@Param("inwardId") Integer inwardId);

    @Query("select ins from Instruction ins where ins.status != 4 and ins.parentGroupId = :groupId")
    List<Instruction> findSlitAndCutInstructionByGroupId (@Param("groupId") Integer groupId);

    @Query("select COALESCE(SUM(ins.plannedWeight),0) from Instruction ins where ins.groupId = :groupId")
    Float sumOfPlannedWeightOfInstructionsHavingGroupId(@Param("groupId") Integer groupId);

    @Query("select COALESCE(SUM(ins.plannedWeight),0) from Instruction ins where ins.parentInstruction.instructionId = :parentInstructionId")
    Float sumOfPlannedWeightOfInstructionHavingParentInstructionId(@Param("parentInstructionId") Integer parentInstructionId);

    @Query("select COALESCE(SUM(ins.plannedLength),0) from Instruction ins where ins.parentInstruction.instructionId = :parentInstructionId")
    Float sumOfPlannedLengthOfInstructionHavingParentInstructionId(@Param("parentInstructionId") Integer parentInstructionId);

    @Query("select new com.steel.product.application.mapper.TotalLengthAndWeight(COALESCE(SUM(ins.plannedLength),0),COALESCE(SUM(ins.plannedWeight),0)) from Instruction ins where ins.parentInstruction.instructionId = :parentInstructionId")
    TotalLengthAndWeight sumOfPlannedLengthAndWeightOfInstructionsHavingParentInstructionId(@Param("parentInstructionId") Integer parentInstructionId);

    @Query("select new com.steel.product.application.mapper.TotalLengthAndWeight(COALESCE(SUM(ins.plannedLength),0),COALESCE(SUM(ins.plannedWeight),0)) from Instruction ins where ins.groupId in :groupIds")
    TotalLengthAndWeight sumOfPlannedLengthAndWeightOfInstructionsHavingGroupId(@Param("groupIds") List<Integer> groupIds);

    List<Instruction> getAllByInstructionIdIn(List<Integer> instructionIds);

    @Query("select pd,ins,COUNT(ins.plannedWeight), (select max(so.special_delivery_instructions) from SalesOrderJswEntity so where so.refno = ins.sono) from PartDetails pd join fetch pd.instructions ins where pd.partDetailsId = :partDetailsId group by ins.plannedWeight,ins.partDetails,ins.process,ins.endUserTagsEntity order by ins.instructionId asc")
    List<Object[]> findPartDetailsJoinFetchInstructions(@Param("partDetailsId") String partDetailsId);

    @Query("select pd,ins,COUNT(ins.plannedWeight), (select max(so.special_delivery_instructions) from SalesOrderJswEntity so where so.refno = ins.sono) from PartDetails pd join fetch pd.instructions ins where parentGroupId in :groupIds group by ins.plannedWeight,ins.partDetails,ins.process,ins.endUserTagsEntity order by ins.instructionId asc")
    List<Object[]> findPartDetailsJoinFetchInstructionsAndGroupIds(@Param("groupIds")List<Integer> groupIds);

    @Query("select pd,ins,COUNT(ins.plannedWeight), (select max(so.special_delivery_instructions) from SalesOrderJswEntity so where so.refno = ins.sono) from PartDetails pd join fetch pd.instructions ins where pd.partDetailsId = :partDetailsId or parentGroupId in :groupIds group by ins.plannedWeight,ins.partDetails,ins.process,ins.endUserTagsEntity  order by ins.instructionId asc")
    List<Object[]> findPartDetailsJoinFetchInstructionsByPartDetailsIdOrGroupIds(@Param("partDetailsId") String partDetailsId,@Param("groupIds")List<Integer> groupIds);

//    @Query(value = "SELECT ANY_VALUE(pd.target_weight) as targetWeight,ANY_VALUE(pd.length) AS length, ANY_VALUE(ins.inwardId) AS inwardId, ANY_VALUE(ins.processId) as processId" +
//            ",ANY_VALUE(ins.plannedWeight) AS plannedWeight,ANY_VALUE(ins.plannedWidth) AS plannedWidth,ANY_VALUE(ins.plannedNoOfPieces) AS plannedNoOfPieces" +
//            ",COUNT(ins.plannedWeight) AS weightCount, ANY_VALUE(ins.plannedLength) as plannedLength, pd.id AS partId" +
//            " FROM product_instruction as ins INNER JOIN product_part_details AS pd ON pd.id = ins.part_details_id" +
//            "  WHERE pd.part_details_id = :partDetailsId GROUP BY ins.plannedWeight,ins.part_details_id ORDER BY pd.id",nativeQuery = true)
//    public List<PartInstruction> findPartDetailsFetchInstructions(@Param("partDetailsId")String partDetailsId);

    Optional<Instruction> findFirstByGroupIdAndIsDeletedFalse(Integer groupId);

    @Query("select ins from Instruction ins join fetch ins.inwardId inw join ins.partDetails pd where pd.id = :partId and ins.process.processId = :processId")
    List<Instruction> findInstructionsByPartIdAndProcessId(@Param("partId")Long partId,@Param("processId")Integer processId);

    List<Instruction> findAllByGroupIdOrParentGroupId(Integer groupId,Integer parentGroupId);

    @Query(value = "select inwardId,sum(case when actualWeight is null then plannedWeight else actualWeight end) as sum " +
            " from product_instruction where status < 4 and groupId is null and isDeleted is false group by inwardId order by inwardId",nativeQuery = true)
    List<Object[]> findSumOfPlannedWeightAndActualWeightForUnprocessed();

    @Query("select count(ins.instructionId) from Instruction ins where ins.partDetails.id = :partDetailsId")
    int getPartCount(@Param("partDetailsId") Long partDetailsId);

	@Modifying
	@Transactional
	@Query("update PartDetails set pdfS3Url=:url where partDetailsId= :partDetailsId ")
	public void updateS3PlanPDF(@Param("partDetailsId") String partDetailsId, @Param("url") String url);

	@Query("select ins from Instruction ins left join fetch ins.inwardId left join fetch ins.parentInstruction where  ins.isDeleted= 0 and ins.inwardId.inwardEntryId = :inwardId and ins.status.statusId = :statusId")
	public List<Instruction> findByStatus(@Param("inwardId") Integer inwardId, @Param("statusId") Integer statusId);

    @Query("select ins from Instruction ins left join fetch ins.inwardId left join fetch ins.parentInstruction where ins.instructionId in :instructionIds and ins.status.statusId in :statusId")
    public List<Instruction> findAllByInstructionIdInAndStatus(@Param("instructionIds") List<Integer> instructionIds, @Param("statusId") List<Integer> statusId);

	@Modifying
	@Query("update Instruction set groupId =:groupId where instructionId in :instructionIds ")
	public void updateInstructionGroupId(@Param("groupId") int groupId, @Param("instructionIds") List<Integer> instructionIds);

	@Query(value = "SELECT distinct coilnumber `Coil No`,customerbatchid `Batch No`," + 
			" (select desc2.vdescription from product_tblmatdescription desc2 where desc2.nmatid=inward.nmatid) as material_desc," + 
			" (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = `inward`.`materialgradeid`) AS `material_grade`," + 
			" ROUND(`fthickness`, 2) as `fthickness`, round(fquantity,2) as `net weight`, " +
			" ROUND(`grossweight`, 2) as `grossweight`, ROUND(`fwidth`, 2) as `fwidth` " +
			" FROM product_tblinwardentry inward WHERE inwardentryid=:inwardId ", nativeQuery = true)
	public List<Object[]> getQRCodeDetails1(@Param("inwardId") Integer inwardId);
	
	@Query("select ins from Instruction ins left join fetch ins.inwardId where ins.inwardId.inwardEntryId = :inwardId and ins.status.statusId = :statusId ")
	public List<Instruction> getQRCodeDetails(@Param("inwardId") Integer inwardId, @Param("statusId") Integer statusId);
	
	@Query(value = "SELECT coilnumber, customercoilid, instructionid,\r\n" + 
			"    (select partyname from product_tblpartydetails partt where partt.npartyid = inw.npartyid) custname,\r\n" + 
			"    (select desc2.vdescription from product_tblmatdescription desc2 where desc2.nmatid=inw.nmatid) as material_desc,\r\n" + 
			"    (select tagg.tag_name from product_enduser_tags tagg where tagg.tag_id=instruction.enduser_tag_id) as enduser_tag_name,\r\n" + 
			"     (select aa.`gradename` from `product_material_grades` aa where aa.`gradeid` = inw.`materialgradeid`) AS `material_grade`,     \r\n" + 
			"     ROUND(`fthickness`, 2) as thickness, round(actualweight, 3) as weight, \r\n" + 
			"     ROUND(`actuallength`, 2) as length, ROUND(`actualwidth`, 2) as width\r\n" + 
			" FROM product_instruction instruction, product_tblinwardentry inw\r\n" + 
			" WHERE instruction.inwardid = inw.inwardentryid\r\n" + 
			" AND instruction.inwardid = :inwardId AND instruction.status = 3 ", nativeQuery = true)
	public List<Object[]> getQRCodeDetails_Finish(@Param("inwardId") Integer inwardId);

	@Modifying
	@Transactional
	@Query("update PartDetails set labelpdfWipS3Url=:url where partDetailsId= :partDetailsId ")
	public void updateS3PlanLabelPDF(@Param("partDetailsId") String partDetailsId, @Param("url") String url);

	@Modifying
	@Transactional
	@Query("update PartDetails set labelpdfFgS3Url=:url, labelUpdatedTime=CURRENT_TIMESTAMP where partDetailsId= :partDetailsId ")
	public void updateS3FGLabelPDF(@Param("partDetailsId") String partDetailsId, @Param("url") String url);

	@Modifying
	//@Transactional
	@Query(value = "update product_instruction set packet_classification_id= :classificationId where inwardid= :inwardId and instructionid= :instructionId", nativeQuery = true)
	public void updateClassification(@Param("instructionId") Integer instructionId, @Param("inwardId") Integer inwardId,
			@Param("classificationId") Integer classificationId);

	@Modifying
	@Query(value = "update product_instruction set additional_weight= :additionalWeight where instructionid= :instructionId", nativeQuery = true)
	public void updateAdditionalWeight(@Param("instructionId") Integer instructionId,
			@Param("additionalWeight") Float additionalWeight);

	@Modifying(clearAutomatically = true)
	@Transactional
	@Query(value = "UPDATE product_instruction SET mmid = :mmid, sono = :sono WHERE instructionid = :instructionId", nativeQuery = true)
	int updateSonoMmid(@Param("sono") String sono, @Param("mmid") String mmid,
			@Param("instructionId") int instructionId);
	
	@Modifying
	@Query(value = "update product_instruction set allocated_soqty = :allocatedSoqty, mmid= :mmId, sono= :soNo where instructionid= :instructionId", nativeQuery = true)
	public void consolidatePlanner(@Param("instructionId") Integer instructionId, @Param("allocatedSoqty") Float totalAllocatedQty, 
			@Param("mmId") String mmId, @Param("soNo") String soNo);

	@Query(value = "select inwardentryid, packet_id, CAST(weight AS DECIMAL(10,2)) weight, CAST(fquantity AS DECIMAL(10,2)) fquantity, classification_tag,status from"
			+ " (SELECT parent.inwardentryid, parent.fquantity, child.status, instructionid packet_id, ifnull(actualweight, plannedweight) weight, "
			+ " (SELECT count(distinct inss.instructionid) cnt FROM product_instruction inss where inss.inwardid=parent.inwardentryid and inss.parentgroupid=child.groupid) as siltcutcnt, "
			+ " (select classification_name from product_packet_classification where classification_id=child.packet_classification_id) as classification_tag "
			+ " FROM product_tblinwardentry parent, product_instruction child "
			+ " where child.isdeleted=0 and parent.inwardentryid = child.inwardid and child.status in (2,3,4) ) a "
			+ " where inwardentryid= :inwardId and CASE WHEN siltcutcnt >0 THEN 1=2 ELSE 1=1 END order by packet_id asc", 
		nativeQuery = true)
	List<Object[]> findPacketsForPositiveTolerence(@Param("inwardId") Integer inwardId);
	
	@Query(value = " select sono, dt, vehicleno, mmid, round((sum(actualweight) / 1000),3) , wearhouse_id, branch_id, round((additional_weight / 1000),3), zbooks_so, pdf_s3_url from ( "
			+ "  SELECT ins.sono, DATE_FORMAT(dc.createdon, '%Y-%m-%d') dt,vehicleno , ins.mmid, sum(ins.actualweight) actualweight,"
			+ " (select wh.ware_house_id from product_tblinwardentry inww, jsw_warehouse_master wh where wh.party_id = inww.npartyid and inww.inwardentryid=ins.inwardid limit 1) wearhouse_id , "
			+ " (select zbooks_so from jsw_sales_order so, jsw_sales_order_child child where so.so_id=child.so_id and child.mm_id = ins.mmid and so.refno = ins.sono limit 1) zbooks_so , "
			+ " (select so.branch_id from jsw_sales_order so, jsw_sales_order_child child, jsw_warehouse_master wh where so.so_id=child.so_id and wh.ware_house_id=child.wearhouse_id and child.mm_id = ins.mmid and so.refno = ins.sono limit 1) branch_id, "
			+ " sum(additional_weight) additional_weight, pdf_s3_url "
			+ " FROM product_tbl_delivery_details dc, product_instruction ins "
			+ " WHERE ins.deliveryid=dc.deliveryid and dc.deliveryid = :dcId group by mmid  ) a "
			+ " where 1=1 group by sono, dt, vehicleno, mmid, wearhouse_id, branch_id, zbooks_so ", nativeQuery = true)
	public List<Object[]> prepareInvAdjustmentRequest(Integer dcId);

	/**
	 * FG references of the packets mapped to a DC (product_instruction.deliveryid = dcId).
	 * Columns: 0 fg_reference_id, 1 fg_inv_stts
	 */
	@Query(value = "SELECT ins.fg_reference_id, MAX(ins.fg_inv_stts) fg_inv_stts FROM product_instruction ins "
			+ " WHERE ins.deliveryid = :dcId AND ins.fg_reference_id IS NOT NULL AND TRIM(ins.fg_reference_id) <> '' "
			+ " GROUP BY ins.fg_reference_id ORDER BY MIN(ins.instructionid)", nativeQuery = true)
	public List<Object[]> prepareDcFgLineItems(@Param("dcId") Integer dcId);

	/** All packet (instruction) ids already tagged with this FG reference - used to RETRY an FG adjustment. */
	@Query(value = "SELECT instructionid FROM product_instruction WHERE fg_reference_id = :fgReferenceId ORDER BY instructionid", nativeQuery = true)
	public List<Integer> findInstructionIdsByFgReferenceId(@Param("fgReferenceId") String fgReferenceId);

	/** All packet (instruction) ids already tagged with this FG reference - used to RETRY an FG adjustment. */
	@Query(value = "SELECT instructionid FROM product_instruction WHERE fg_inv_stts in ('SUCCESS') and fg_reference_id = :fgReferenceId ORDER BY instructionid", nativeQuery = true)
	public List<Integer> findInstructionIdsByFgReferenceIdForCancel(@Param("fgReferenceId") String fgReferenceId);

	/** FG reference of each given packet - used to split an FGtoWIP by cut. Columns: 0 instructionid, 1 fg_reference_id */
	@Query(value = "SELECT instructionid, fg_reference_id FROM product_instruction WHERE fg_inv_stts in ('SUCCESS') and instructionid IN (:instructionIds) ORDER BY instructionid", nativeQuery = true)
	public List<Object[]> findFgReferenceIdsByInstructionIdsForCancel(@Param("instructionIds") List<Integer> instructionIds);

	/** FG reference of each given packet - used to split an FGtoWIP by cut. Columns: 0 instructionid, 1 fg_reference_id */
	@Query(value = "SELECT instructionid, fg_reference_id FROM product_instruction WHERE instructionid IN (:instructionIds) ORDER BY instructionid", nativeQuery = true)
	public List<Object[]> findFgReferenceIdsByInstructionIds(@Param("instructionIds") List<Integer> instructionIds);

	@Query(value = "SELECT count(*) FROM product_instruction WHERE fg_reference_id = :fgReferenceId", nativeQuery = true)
	public long countByFgReferenceId(@Param("fgReferenceId") String fgReferenceId);

	@Modifying
	@Transactional
	@Query(value = "UPDATE product_instruction SET fg_inv_stts = :fgInvStts WHERE fg_reference_id = :fgReferenceId", nativeQuery = true)
	public int updateFgInvStatus(@Param("fgReferenceId") String fgReferenceId, @Param("fgInvStts") String fgInvStts);

	@Query(value = "select round(sum(actualweight) / 1000, 3), mmid, coilnumber, max(batch_id), "
			+ " round(sum(coalesce(additional_weight, 0)) / 1000, 3) from ( "
			+ " SELECT ins.mmid, ins.actualweight, "
			+ " (SELECT inw.coilnumber FROM product_tblinwardentry inw WHERE inw.inwardentryid=ins.inwardid LIMIT 1) coilnumber,"
			+ " (SELECT inw.batch_id FROM product_tblinwardentry inw WHERE inw.inwardentryid=ins.inwardid LIMIT 1) batch_id, "
			+ " ins.additional_weight "
			+ " FROM product_tbl_delivery_details dc, product_instruction ins "
			+ " WHERE ins.deliveryid=dc.deliveryid and dc.deliveryid = :dcId ) a "
			+ " where mmid = :mmid "
			+ " group by mmid, coilnumber", nativeQuery = true)
	public List<Object[]> prepareInvAdjustmentFrom(Integer dcId, String mmid);
	
	@Modifying
	@Query(value = "update product_instruction set allocated_soqty = 0 where instructionid= :instructionId", nativeQuery = true)
	public void unAllocatCP(@Param("instructionId") Integer instructionId);

	List<Instruction> findBySonoAndMmidAndInwardIdAndPlannedWeight(String sono, String mmid, InwardEntry inwardId,
			Float plannedWeight);

}
