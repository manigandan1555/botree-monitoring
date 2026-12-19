package com.botree.agent.export;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * Builds XLSX byte payloads for salesman reconciliation reports. Kept available
 * for admin-side rendering or future attachment delivery; agent monitors
 * currently emit summary {@code AlertEvent}s instead of attaching Excel.
 */
@Slf4j
public class ExcelGenerator {

    public static byte[] generateSalesmanReconExcel(List<SalesmanWiseCustomerRecon> rows) {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("SalesmanRecon");
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);

            String[] headers = {
                    "cmpCode", "distrCode", "SalesmanCode",
                    "routeCode", "customerCount",
                    "sfaCustomerCount", "customerCountMatch"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowNum = 1;
            for (SalesmanWiseCustomerRecon r : rows) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(r.getCmpCode());
                row.createCell(1).setCellValue(r.getDistrCode());
                row.createCell(2).setCellValue(r.getSalesmanCode());
                row.createCell(3).setCellValue(r.getRouteCode());
                row.createCell(4).setCellValue(safe(r.getCustomerCount()));
                row.createCell(5).setCellValue(safe(r.getSfaCustomerCount()));
                row.createCell(6).setCellValue(r.getCustomerCountMatch());
            }
            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Excel generation failed", e);
        }
    }

    public static byte[] generateReconciliationExcel(List<SalesmanReconciliationReport> rows) {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            SXSSFSheet sheet = (SXSSFSheet) workbook.createSheet("SalesmanRecon");
            sheet.trackAllColumnsForAutoSizing();

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            String[] headers = {
                    "SalesmanCode", "distributorCount", "sfaDistributorCount", "distributorMatch",
                    "beatCount", "sfaBeatCount", "beatMatch", "beatAvailable",
                    "todaysBeatCount", "sfaTodaysBeatCount", "todaysBeatMatch", "todaysBeatAvailable",
                    "customerCount", "sfaCustomerCount", "customerMatch", "customerAvailable",
                    "iStoreDashboardCount", "sfaIStoreDashboardCount", "iStoreDashboardMatch", "iStoreDashboardAvailable",
                    "iStoreCustomerCount", "sfaIStoreCustomerCount", "iStoreCustomerMatch", "iStoreCustomerAvailable",
                    "productCount", "sfaProductCount", "productMatch", "productAvailable"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowNum = 1;
            for (SalesmanReconciliationReport p : rows) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(String.valueOf(p.getSalesmanCode()));
                row.createCell(1).setCellValue(safe(p.getDistributorCount()));
                row.createCell(2).setCellValue(safe(p.getSfaDistributorCount()));
                row.createCell(3).setCellValue(p.getDistributorMatch());
                row.createCell(4).setCellValue(safe(p.getBeatCount()));
                row.createCell(5).setCellValue(safe(p.getSfaBeatCount()));
                row.createCell(6).setCellValue(p.getBeatMatch());
                row.createCell(7).setCellValue(p.getBeatAvailable());
                row.createCell(8).setCellValue(safe(p.getTodaysBeatCount()));
                row.createCell(9).setCellValue(safe(p.getSfaTodaysBeatCount()));
                row.createCell(10).setCellValue(p.getTodaysBeatMatch());
                row.createCell(11).setCellValue(p.getTodaysBeatAvailable());
                row.createCell(12).setCellValue(safe(p.getCustomerCount()));
                row.createCell(13).setCellValue(safe(p.getSfaCustomerCount()));
                row.createCell(14).setCellValue(p.getCustomerMatch());
                row.createCell(15).setCellValue(p.getCustomerAvailable());
                row.createCell(16).setCellValue(safe(p.getIStoreDashboardCount()));
                row.createCell(17).setCellValue(safe(p.getSfaIStoreDashboardCount()));
                row.createCell(18).setCellValue(p.getIStoreDashboardMatch());
                row.createCell(19).setCellValue(p.getIStoreDashboardAvailable());
                row.createCell(20).setCellValue(safe(p.getIStoreCustomerCount()));
                row.createCell(21).setCellValue(safe(p.getSfaIStoreCustomerCount()));
                row.createCell(22).setCellValue(p.getIStoreCustomerMatch());
                row.createCell(23).setCellValue(p.getIStoreCustomerAvailable());
                row.createCell(24).setCellValue(safe(p.getProductCount()));
                row.createCell(25).setCellValue(safe(p.getSfaProductCount()));
                row.createCell(26).setCellValue(p.getProductMatch());
                row.createCell(27).setCellValue(p.getProductAvailable());
            }
            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Excel generation failed", e);
        }
    }

    private static int safe(Integer value) { return value == null ? 0 : value; }
}
