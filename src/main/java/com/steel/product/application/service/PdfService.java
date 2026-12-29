package com.steel.product.application.service;

import com.lowagie.text.DocumentException;
import com.steel.product.application.dto.instruction.InstructionFinishDto;
import com.steel.product.application.dto.material.MaterialResponseDto;
import com.steel.product.application.dto.pdf.*;
import com.steel.product.application.dto.qrcode.QRCodeResponse;
import com.steel.product.application.dto.salesorder.SalesOrderListResponse;
import com.steel.product.application.entity.CompanyDetails;
import com.steel.product.application.entity.Instruction;
import com.steel.product.application.entity.InwardEntry;
import com.steel.product.jswone.service.MaterialMasterJswService;

import lombok.extern.log4j.Log4j2;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.xhtmlrenderer.pdf.ITextRenderer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Log4j2
public class PdfService {

    private InwardEntryService inwardEntryService;
    private CompanyDetailsService companyDetailsService;
	private SpringTemplateEngine templateEngine;
	private InstructionService instructionService;
	private AWSS3Service awsS3Service;
	private PartDetailsService partDetailsService;
	private LabelPrintPDFGenerator labelPrintPDFGenerator;
	private MaterialMasterJswService materialMasterJswService;
	private SalesOrderService salesOrderService;

	@Value("${aws.s3.bucketPDFs}")
	private String bucketName;

	@Autowired
	public PdfService(InwardEntryService inwardEntryService, CompanyDetailsService companyDetailsService,
			SpringTemplateEngine templateEngine, InstructionService instructionService, AWSS3Service awsS3Service,
			PartDetailsService partDetailsService, LabelPrintPDFGenerator labelPrintPDFGenerator,
			MaterialMasterJswService materialMasterJswService, SalesOrderService salesOrderService) {
		this.inwardEntryService = inwardEntryService;
		this.companyDetailsService = companyDetailsService;
		this.templateEngine = templateEngine;
		this.instructionService = instructionService;
		this.awsS3Service = awsS3Service;
		this.partDetailsService = partDetailsService;
		this.labelPrintPDFGenerator = labelPrintPDFGenerator;
		this.materialMasterJswService = materialMasterJswService;
		this.salesOrderService = salesOrderService;
	}

    public File generateInwardPdf(PdfDto pdfDto) throws IOException, org.dom4j.DocumentException, DocumentException {
        Context context = getInwardContext(pdfDto);
        String html = loadAndFillTemplate(context, pdfDto.getProcessId());
        return renderPdfInstruction(html, "inward", ""+pdfDto.getInwardId(), "INWARD_PDF");
    }

    public File generatePlanPdf(PartDto partDto) throws IOException, org.dom4j.DocumentException, DocumentException {
        Context context = getPlanContext(partDto);
        InwardEntryPdfDto inwardEntryPdfDto = (InwardEntryPdfDto)context.getVariable("inward");
        String html = loadAndFillTemplate(context,Integer.parseInt(inwardEntryPdfDto.getVProcess()));
        return renderPdfInstruction(html, "inward", partDto.getPartDetailsId(), "PLAN_PDF");
    }

    public File generateDeliveryPdf(DeliveryPdfDto deliveryPdfDto) throws IOException, org.dom4j.DocumentException, DocumentException {
    	log.info("Inside generateDeliveryPdf");
    	Context context = getDeliveryContext(deliveryPdfDto);
        String html = loadAndFillDeliveryTemplate(context, deliveryPdfDto);
        int deliverId=0;
        
        if(deliveryPdfDto.getInstructionIds()!=null && deliveryPdfDto.getInstructionIds().size()>0) {
            List<InwardEntry> inwardEntries = inwardEntryService.findDeliveryItemsByInstructionIds(deliveryPdfDto.getInstructionIds());
            InwardEntry inwardEntry =inwardEntries.get(0);
            for ( Instruction instruction : inwardEntry.getInstructions()) {
            	deliverId = instruction.getDeliveryDetails().getDeliveryId();
            }
        }
    	log.info("Before rendering the PDF");
        return renderPdfInstruction(html, "delivery", ""+deliverId, "DC_PDF");
    }

    private String loadAndFillDeliveryTemplate(Context context, DeliveryPdfDto deliveryPdfDto) {
    	DeliveryChallanPdfDto deliveryChallanPdfDto = (DeliveryChallanPdfDto)context.getVariable("deliveryChallan");
        if("Y".equals(deliveryChallanPdfDto.getShowAmtDcPdfFlg())) {
            return templateEngine.process("DC-slit", context);
        } else {
            return templateEngine.process("DC-slit-without_price.html", context);
        }
    }

	private Context getDeliveryContext(DeliveryPdfDto deliveryPdfDto) {
		Context context = new Context();
		List<InwardEntry> inwardEntries = inwardEntryService.findDeliveryItemsByInstructionIds(deliveryPdfDto.getInstructionIds());
		CompanyDetails companyDetails = companyDetailsService.findById(1);

		DeliveryChallanPdfDto deliveryChallanPdfDto = new DeliveryChallanPdfDto(companyDetails, inwardEntries, materialMasterJswService);
		SalesOrderListResponse resp = salesOrderService.getSoNoAndCustCode(deliveryPdfDto.getInstructionIds());
		if (resp != null) {
			deliveryChallanPdfDto.setSoNumber(resp.getSoNumber());
			//deliveryChallanPdfDto.setCustomerCode(resp.getCustomerCode());
		}
		context.setVariable("deliveryChallan", deliveryChallanPdfDto);
		return context;
	}

    private File renderPdf(String html,String filename) throws IOException, DocumentException {
        File file = File.createTempFile("aspen-steel-"+filename, ".pdf");
        OutputStream outputStream = new FileOutputStream(file);
        ITextRenderer renderer = new ITextRenderer(20f * 4f / 3f, 20);
        renderer.setDocumentFromString(html, new ClassPathResource("/").getURL().toExternalForm());
        renderer.layout();
        renderer.createPDF(outputStream);        
        outputStream.close();
        file.deleteOnExit();
        return file;
    }

    private File renderPdfInstruction(String html, String filename, String id, String processType) throws IOException, DocumentException {
        File file = File.createTempFile("aspen-steel-"+filename, ".pdf");
		File labelFile = File.createTempFile("labelprintInward_" +System.currentTimeMillis(), ".pdf");
        OutputStream outputStream = new FileOutputStream(file);
        ITextRenderer renderer = new ITextRenderer(20f * 4f / 3f, 20);
        renderer.setDocumentFromString(html, new ClassPathResource("/").getURL().toExternalForm());
        renderer.layout();
        renderer.createPDF(outputStream);
    
		try {
			String fileUrl = "";
			if("INWARD_PDF".equals(processType)) {
				fileUrl = awsS3Service.uploadPDFFileToS3Bucket(bucketName, file, "INWARD_"+id);
				instructionService.updateS3InwardPDF(Integer.parseInt(id), "INWARD_"+id);
			} else if("PLAN_PDF".equals(processType)) {
				fileUrl = awsS3Service.uploadPDFFileToS3Bucket(bucketName, file, id);
				instructionService.updateS3PlanPDF(id, fileUrl);
			} else if("DC_PDF".equals(processType)) {
				log.info("uploading the file to AWS for DC_PDF  == "+"DC_"+id+", file == "+file);
				fileUrl = awsS3Service.uploadPDFFileToS3Bucket(bucketName, file, "DC_"+id);
				instructionService.updateS3DCPDF(Integer.parseInt(id), "DC_"+id);
			}
			log.info("fileUrl == "+fileUrl);
		} catch (Exception e) {
			log.info("Error while uploading pdf - " + e.getMessage());
		}
       
		// below code is for label print file save in S3
		try {
			LabelPrintDTO labelPrintDTO=new LabelPrintDTO();
			 
			if("INWARD_PDF".equals(processType)) {
				labelPrintDTO.setInwardEntryId(Integer.parseInt(id));
				labelPrintDTO.setProcess("inward");
				QRCodeResponse resp = inwardEntryService.getInwardQRCodeDetails(labelPrintDTO.getInwardEntryId());
				labelFile = labelPrintPDFGenerator.renderInwardLabelPrintPDF(labelPrintDTO, resp, labelFile);
				file=labelFile;
				awsS3Service.uploadPDFFileToS3Bucket(bucketName, labelFile, "InwardLabel_"+id);
				inwardEntryService.updateS3InwardLabelPDF(Integer.parseInt(id), "InwardLabel_"+id);
			} else if ("PLAN_PDF".equalsIgnoreCase(processType)) {
				labelPrintDTO.setPartDetailsId(id);
				labelPrintDTO.setProcess("wip");
				labelFile = labelPrintPDFGenerator.renderWIPLabelPrintPDF(labelPrintDTO, labelFile);
				awsS3Service.uploadPDFFileToS3Bucket(bucketName, labelFile, "PlanLabel_"+id);
				instructionService.updateS3PlanLabelPDF(id, "PlanLabel_"+id);
			}
		} catch (Exception e) {
			e.printStackTrace();
		}		
        outputStream.close();
        file.deleteOnExit();
        labelFile.deleteOnExit();
        return file;
    }

    public File renderQRCodePdfInstruction(String filename, String id, String processType, byte[] byteArray) throws IOException {
        File file = File.createTempFile(filename, ".pdf");
    
		try {
			String fileUrl = "";
			if ("QRCODE_INWARD_PDF".equals(processType)) {
				OutputStream out = new FileOutputStream(file);
				out.write(byteArray);
				out.close();
				fileUrl = awsS3Service.uploadPDFFileToS3Bucket(bucketName, file, "QRCODE_INWARD_" + id);
				inwardEntryService.updateQRCodeS3InwardPDF(id, "QRCODE_INWARD_" + id);
			} else if ("QRCODE_PLAN_PDF".equals(processType)) {
				OutputStream out = new FileOutputStream(file);
				out.write(byteArray);
				out.close();
				fileUrl = awsS3Service.uploadPDFFileToS3Bucket(bucketName, file, "QRCODE_PLAN_" + id);
				partDetailsService.updatePartDetailsS3PDF(id, "QRCODE_PLAN_" + id);
			}  else if ("QRCODE_EDITFINISH_PDF".equals(processType)) {
				OutputStream out = new FileOutputStream(file);
				out.write(byteArray);
				out.close();
				fileUrl = awsS3Service.uploadPDFFileToS3Bucket(bucketName, file, "QRCODE_EDITFINISH_" + id);
				inwardEntryService.updateQRCodeEditFinish(id, "QRCODE_EDITFINISH_" + id);
			} 
			log.info("fileUrl == "+fileUrl);
		} catch (Exception e) {
			//e.printStackTrace();
			log.info("Error while uploading pdf - " + e.getMessage());
		}
        file.deleteOnExit();
        return file;
    }

    private Context getInwardContext(PdfDto pdfDto) {
        Context context = new Context();
        Integer slitAndCutProcessId = 3;
        InwardEntry inwardEntry;
        List<InstructionResponsePdfDto> instructionResponsePdfDtos;
        List<InstructionResponsePdfDto> instructionsSlit = null;
        List<InstructionResponsePdfDto> instructionsCut = null;
        InwardEntryPdfDto inwardEntryPdfDto;
        if (pdfDto.getProcessId() != null && pdfDto.getProcessId().equals(slitAndCutProcessId)) {
            List<Instruction> instructions = instructionService.findSlitAndCutInstructionByInwardId(pdfDto.getInwardId());
            inwardEntry = instructions.get(0).getInwardId();
            instructionsCut = instructions.stream()
                    .filter(ins -> ins.getProcess().getProcessId() == 3)
                    .map(ins -> Instruction.valueOfInstructionPdf(ins, null,null))
                    .collect(Collectors.toList());
            instructionsSlit = instructions.stream()
                    .filter(ins -> ins.getProcess().getProcessId() == 2)
                    .map(ins -> Instruction.valueOfInstructionPdf(ins, null, null))
                    .collect(Collectors.toList());
            instructionResponsePdfDtos = null;
            inwardEntryPdfDto = InwardEntry.valueOf(inwardEntry, instructionsCut, instructionsSlit);
        } else if (pdfDto.getProcessId() != null) {
            inwardEntry = inwardEntryService.getByEntryId(pdfDto.getInwardId());
            instructionResponsePdfDtos = inwardEntry.getInstructions()
                    .stream().filter(ins -> ins.getProcess().getProcessId() == pdfDto.getProcessId())
                    .map(i -> Instruction.valueOfInstructionPdf(i, null, null ))
                    .collect(Collectors.toList());
            inwardEntryPdfDto = InwardEntry.valueOf(inwardEntry, instructionResponsePdfDtos);
    		MaterialResponseDto materialGradeDto = materialMasterJswService.getGradeProductName(inwardEntry.getMmId());
    		inwardEntryPdfDto.setMaterialGradeName(materialGradeDto.getMaterialGrade().getGradeName());
    		inwardEntryPdfDto.setMatDescription(materialGradeDto.getDescription());
        } else {
            inwardEntry = inwardEntryService.getByEntryId(pdfDto.getInwardId());
            instructionResponsePdfDtos = null;
            inwardEntryPdfDto = InwardEntry.valueOf(inwardEntry, instructionResponsePdfDtos);
    		MaterialResponseDto materialGradeDto = materialMasterJswService.getGradeProductName(inwardEntry.getMmId());
    		inwardEntryPdfDto.setMaterialGradeName(materialGradeDto.getMaterialGrade().getGradeName());
    		inwardEntryPdfDto.setMatDescription(materialGradeDto.getDescription());
        }
        context.setVariable("inward", inwardEntryPdfDto);
        return context;
    }

    private Context getPlanContext(PartDto partDto) {
        Context context = new Context();
        InwardEntryPdfDto inwardEntryPdfDto = instructionService.findQRCodeInwardJoinFetchInstructionsAndPartDetails(partDto.getPartDetailsId(), partDto.getGroupIds());
        context.setVariable("inward", inwardEntryPdfDto);
        return context;
    }

    private String loadAndFillTemplate(Context context, Integer processId) {
        if (processId != null && ( processId == 1 || processId == 9 || processId == 10 )) {
            return templateEngine.process("Cutting-slip", context);
        } else if (processId != null && processId == 2) {
            return templateEngine.process("Slitting-slip", context);
        } else if (processId != null && (processId == 3 || processId == 11)) {
            return templateEngine.process("SlitAndCut-slip", context);
        } else {
            return templateEngine.process("Inward",context);
        }
    }

	public File renderFGLabelPrintPDF(Integer inwardId, InstructionFinishDto instructionFinishDto) throws IOException {
		File labelFile = File.createTempFile("labelprintFG_" + System.currentTimeMillis(), ".pdf");
		try {
			LabelPrintDTO labelPrintDTO = new LabelPrintDTO();
			labelPrintDTO.setInwardEntryId(inwardId);
			labelFile = labelPrintPDFGenerator.renderFGLabelPrintPDF(labelPrintDTO, instructionFinishDto, labelFile);
			awsS3Service.uploadPDFFileToS3Bucket(bucketName, labelFile, "FGLabel_" + inwardId);
			inwardEntryService.updateS3InwardLabelPDF(inwardId, "FGLabel_" + inwardId);
		} catch (Exception e) {
			e.printStackTrace();
		}
		return labelFile;
	}

	public File labelPrint(InstructionFinishDto instructionFinishDto) throws Exception {

		File labelFile = File.createTempFile("labelprintfg_" + System.currentTimeMillis(), ".pdf");
		try {
			List<Instruction> instructionsq = instructionService.getAllByInstructionIdIn(instructionFinishDto.getInstructionDtos().stream().map(ins -> ins.getInstructionId()).collect(Collectors.toList()));

			Map<String, Instruction> instructionsMap = new HashMap<>();
			for (Instruction instruction : instructionsq) {
				instructionsMap.put(instruction.getPartDetails().getPartDetailsId(), instruction);
			}
			log.info("instructionsMap = " + instructionsMap);
			for (Map.Entry<String, Instruction> entry : instructionsMap.entrySet()) {
				String partDetailsId = entry.getKey();
				log.info("partDetailsId = " + partDetailsId +", is Started ");
				labelFile = File.createTempFile("labelprintfg_" + partDetailsId, ".pdf");
				LabelPrintDTO labelPrintDTO = new LabelPrintDTO();
				labelPrintDTO.setPartDetailsId(partDetailsId);
				labelPrintDTO.setProcess("fg");
				labelFile = labelPrintPDFGenerator.renderFGLabelPrintPDF(labelPrintDTO, instructionFinishDto, labelFile);
				log.info("FG Label File Generated Successfully..!");
				awsS3Service.uploadPDFFileToS3Bucket(bucketName, labelFile, "FGLabel_" + partDetailsId);
				log.info("FG Label File uploaded in S3 ");
				instructionService.updateS3FGLabelPDF(partDetailsId, "FGLabel_" + partDetailsId);
				log.info("FG Label Print "+labelFile.getAbsolutePath()+" generated successfully..!");
			}

		} catch (Exception e) {
			e.printStackTrace();
		}
		labelFile.deleteOnExit();
		return labelFile;
	}
	
	 
}
