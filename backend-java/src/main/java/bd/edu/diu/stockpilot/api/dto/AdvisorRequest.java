package bd.edu.diu.stockpilot.api.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
public final class AdvisorRequest {
    @Size(max=3) private List<@NotBlank String> forecastIds=List.of();
    private BigDecimal transportBdt,handlingBdt,otherCostBdt,partialSaleKg,partialAdditionalExpenseBdt;
    @Min(1) @Max(24) private Integer maxQualityAgeHours=24;
    @Min(0) @Max(7) private Integer maxMarketAgeDays=1;
    @Pattern(regexp="en|bn") private String language;
    public AdvisorRequest() { }
    public List<String> getForecastIds() { return forecastIds; }
    public void setForecastIds(List<String> value) { forecastIds=value; }
    public BigDecimal getTransportBdt() { return transportBdt; }
    public void setTransportBdt(BigDecimal value) { transportBdt=value; }
    public BigDecimal getHandlingBdt() { return handlingBdt; }
    public void setHandlingBdt(BigDecimal value) { handlingBdt=value; }
    public BigDecimal getOtherCostBdt() { return otherCostBdt; }
    public void setOtherCostBdt(BigDecimal value) { otherCostBdt=value; }
    public BigDecimal getPartialSaleKg() { return partialSaleKg; }
    public void setPartialSaleKg(BigDecimal value) { partialSaleKg=value; }
    public BigDecimal getPartialAdditionalExpenseBdt() { return partialAdditionalExpenseBdt; }
    public void setPartialAdditionalExpenseBdt(BigDecimal value) { partialAdditionalExpenseBdt=value; }
    public Integer getMaxQualityAgeHours() { return maxQualityAgeHours; }
    public void setMaxQualityAgeHours(Integer value) { maxQualityAgeHours=value; }
    public Integer getMaxMarketAgeDays() { return maxMarketAgeDays; }
    public void setMaxMarketAgeDays(Integer value) { maxMarketAgeDays=value; }
    public String getLanguage() { return language; }
    public void setLanguage(String value) { language=value; }
}
