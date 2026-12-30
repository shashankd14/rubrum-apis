package com.steel.product.application.dto.inward;

import java.util.ArrayList;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;

import org.springframework.web.multipart.MultipartFile;

public class InwardDto {

	private int inwardId;

	private int partyId;

	private int locationId;

	private String purposeType;

	//@NotBlank(message = "Coil Number is mandatory")
	private String coilNumber;

	private String batchNumber;

	private String inwardDate;

	private String billDate;

	private String vehicleNumber;

	private String invoiceDate;

	private String customerCoilId;

	private String customerInvoiceNo;

	private String customerBatchId;

	private String invoiceNumber;

	private int materialId;

	private int materialGradeId;

	private float width;

	private float thickness;

	private float length;

	private float grossWeight;

	private int statusId;

	private String process;

	private String tdcNo;

	private float fQuantity;

	//@NotNull(message = "ValueOfGoods is mandatory")
	//@DecimalMin(value = "0.0", inclusive = false, message = "Value Of Goods must be greater than 0")
	///@Digits(integer = 10, fraction = 2, message = "Value Of Goods must be a valid number with up to 2 decimal places")
	private Float valueOfGoods;

	private ArrayList<MultipartFile> inwardFiles;

	private String testCertificateNumber;

	private MultipartFile testCertificateFile;

	private String remarks;

	private String parentCoilNumber;

	//@NotBlank(message = "Inward Type is mandatory")
	//@Pattern(regexp = "^(Coil|Sheet)$", message = "Inward Type must be either Coil or Sheet")
	private String inwardType;

	private int packetClassificationId;

	private int endUserTagId;

	private Integer noofpieces;

	public int getInwardId() {
		return this.inwardId;
	}

	public void setInwardId(int inwardId) {
		this.inwardId = inwardId;
	}

	public int getPartyId() {
		return this.partyId;
	}

	public void setPartyId(int partyId) {
		this.partyId = partyId;
	}

	public String getPurposeType() {
		return this.purposeType;
	}

	public void setPurposeType(String purposeType) {
		this.purposeType = purposeType;
	}

	public String getCoilNumber() {
		return this.coilNumber;
	}

	public void setCoilNumber(String coilNumber) {
		this.coilNumber = coilNumber;
	}

	public String getInwardDate() {
		return this.inwardDate;
	}

	public void setInwardDate(String inwardDate) {
		this.inwardDate = inwardDate;
	}

	public String getVehicleNumber() {
		return this.vehicleNumber;
	}

	public void setVehicleNumber(String vehicleNumber) {
		this.vehicleNumber = vehicleNumber;
	}

	public String getInvoiceDate() {
		return this.invoiceDate;
	}

	public void setInvoiceDate(String invoiceDate) {
		this.invoiceDate = invoiceDate;
	}

	public String getInvoiceNumber() {
		return this.invoiceNumber;
	}

	public void setInvoiceNumber(String invoiceNumber) {
		this.invoiceNumber = invoiceNumber;
	}

	public int getMaterialId() {
		return this.materialId;
	}

	public void setMaterialId(int materialId) {
		this.materialId = materialId;
	}

	public float getWidth() {
		return this.width;
	}

	public void setWidth(float width) {
		this.width = width;
	}

	public float getThickness() {
		return this.thickness;
	}

	public void setThickness(float thickness) {
		this.thickness = thickness;
	}

	public float getLength() {
		return this.length;
	}

	public void setLength(float length) {
		this.length = length;
	}

	public int getStatusId() {
		return this.statusId;
	}

	public void setStatusId(int statusId) {
		this.statusId = statusId;
	}

	public String getProcess() {
		return this.process;
	}

	public void setProcess(String process) {
		this.process = process;
	}
 

	public float getfQuantity() {
		return fQuantity;
	}

	public void setfQuantity(float fQuantity) {
		this.fQuantity = fQuantity;
	}

	public void setValueOfGoods(Float valueOfGoods) {
		this.valueOfGoods = valueOfGoods;
	}

	public int getMaterialGradeId() {
		return this.materialGradeId;
	}

	public void setMaterialGradeId(int materialGradeId) {
		this.materialGradeId = materialGradeId;
	}

	public ArrayList<MultipartFile> getInwardFiles() {
		return inwardFiles;
	}

	public void setInwardFiles(ArrayList<MultipartFile> inwardFiles) {
		this.inwardFiles = inwardFiles;
	}

	public MultipartFile getTestCertificateFile() {
		return testCertificateFile;
	}

	public void setTestCertificateFile(MultipartFile testCertificateFile) {
		this.testCertificateFile = testCertificateFile;
	}

	public String getBatchNumber() {
		return batchNumber;
	}

	public void setBatchNumber(String batchNumber) {
		this.batchNumber = batchNumber;
	}

	public String getBillDate() {
		return billDate;
	}

	public void setBillDate(String billDate) {
		this.billDate = billDate;
	}

	public String getCustomerCoilId() {
		return customerCoilId;
	}

	public void setCustomerCoilId(String customerCoilId) {
		this.customerCoilId = customerCoilId;
	}

	public String getCustomerBatchId() {
		return customerBatchId;
	}

	public void setCustomerBatchId(String customerBatchId) {
		this.customerBatchId = customerBatchId;
	}

	public float getGrossWeight() {
		return grossWeight;
	}

	public void setGrossWeight(float grossWeight) {
		this.grossWeight = grossWeight;
	}

	public String getTestCertificateNumber() {
		return testCertificateNumber;
	}

	public void setTestCertificateNumber(String testCertificateNumber) {
		this.testCertificateNumber = testCertificateNumber;
	}

	public String getCustomerInvoiceNo() {
		return customerInvoiceNo;
	}

	public void setCustomerInvoiceNo(String customerInvoiceNo) {
		this.customerInvoiceNo = customerInvoiceNo;
	}

	public String getRemarks() {
		return remarks;
	}

	public void setRemarks(String remarks) {
		this.remarks = remarks;
	}

	public float getValueOfGoods() {
		return valueOfGoods;
	}

	public void setValueOfGoods(float valueOfGoods) {
		this.valueOfGoods = valueOfGoods;
	}

	public String getParentCoilNumber() {
		return parentCoilNumber;
	}

	public void setParentCoilNumber(String parentCoilNumber) {
		this.parentCoilNumber = parentCoilNumber;
	}

	public String getTdcNo() {
		return tdcNo;
	}

	public void setTdcNo(String tdcNo) {
		this.tdcNo = tdcNo;
	}

	public int getLocationId() {
		return locationId;
	}

	public void setLocationId(int locationId) {
		this.locationId = locationId;
	}

	public Integer getPacketClassificationId() {
		return packetClassificationId;
	}

	public void setPacketClassificationId(Integer packetClassificationId) {
		this.packetClassificationId = packetClassificationId;
	}

	public Integer getEndUserTagId() {
		return endUserTagId;
	}

	public void setEndUserTagId(Integer endUserTagId) {
		this.endUserTagId = endUserTagId;
	}

	public Integer getNoofpieces() {
		return noofpieces;
	}

	public void setNoofpieces(Integer noofpieces) {
		this.noofpieces = noofpieces;
	}

	public String getInwardType() {
		return inwardType;
	}

	public void setInwardType(String inwardType) {
		this.inwardType = inwardType;
	}

	public void setPacketClassificationId(int packetClassificationId) {
		this.packetClassificationId = packetClassificationId;
	}

	public void setEndUserTagId(int endUserTagId) {
		this.endUserTagId = endUserTagId;
	}

}
