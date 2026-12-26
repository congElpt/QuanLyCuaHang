package vn.taphoa.pos.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;

@Service
public class VietQrService {
    @Value("${payment.vietqr.bank-id:}")
    private String bankId;
    @Value("${payment.vietqr.account-no:}")
    private String accountNo;
    @Value("${payment.vietqr.account-name:}")
    private String accountName;

    public boolean configured() {
        return !bankId.isBlank() && !accountNo.isBlank() && !accountName.isBlank();
    }

    public String imageUrl(BigDecimal amount, String reference) {
        if (!configured()) return null;
        String path = "https://img.vietqr.io/image/" + bankId + "-" + accountNo + "-compact2.png";
        return UriComponentsBuilder.fromUriString(path).queryParam("amount", amount.stripTrailingZeros().toPlainString()).queryParam("addInfo", reference).queryParam("accountName", accountName).build().encode().toUriString();
    }
}
