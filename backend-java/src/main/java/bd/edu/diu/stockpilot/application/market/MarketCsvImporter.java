package bd.edu.diu.stockpilot.application.market;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.Observation;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Bounded strict CSV, matching the existing unquoted Java fixture convention. */
public final class MarketCsvImporter {
    public static final String HEADER="productId,marketId,observedOn,priceBdt,unit,priceType,provenance,source,sourceReference,verified";
    public List<String> lines(byte[] content) {
        if (content.length==0 || content.length>1048576) { throw new IllegalArgumentException("CSV must contain1..1048576 bytes"); }
        try {
            var decoder=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
            String text=decoder.decode(ByteBuffer.wrap(content)).toString(); if (text.startsWith("\uFEFF")) { text=text.substring(1); }
            List<String> result=new ArrayList<>();
            // Try-with-resources mirrors existing Java file-handling; no uploaded paths are trusted.
            try (BufferedReader reader=new BufferedReader(new StringReader(text))) {
                if (!HEADER.equals(reader.readLine())) { throw new IllegalArgumentException("CSV header must be: "+HEADER); }
                String line; while ((line=reader.readLine())!=null) {
                    if (result.size()>=1000) { throw new IllegalArgumentException("CSV exceeds1000 rows"); } result.add(line);
                }
            }
            if (result.isEmpty()) { throw new IllegalArgumentException("CSV contains no data rows"); } return result;
        } catch (IOException ex) { throw new IllegalArgumentException("CSV must be well-formed UTF-8"); }
    }
    public Observation row(String line) {
        if (line.contains("\"")) { throw new IllegalArgumentException("Quoted fields are unsupported; use ten unquoted fields"); }
        String[] fields=line.split(",",-1); if (fields.length!=10) { throw new IllegalArgumentException("Expected ten fields"); }
        for (int i=0;i<fields.length;i++) { fields[i]=fields[i].strip(); }
        Observation row=new Observation(); row.setProductId(fields[0]); row.setMarketId(fields[1]); row.setObservedOn(LocalDate.parse(fields[2]));
        row.setPriceBdt(new BigDecimal(fields[3])); row.setUnit(fields[4]); row.setPriceType(fields[5]); row.setProvenance(DataProvenance.valueOf(fields[6]));
        row.setSource(fields[7]); row.setSourceReference(fields[8]);
        if (!Set.of("true","false").contains(fields[9])) { throw new IllegalArgumentException("verified must be true or false"); }
        row.setVerified(Boolean.valueOf(fields[9])); return row;
    }
}
