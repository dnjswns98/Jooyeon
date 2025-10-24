package jooyeon.application.account.dto;

import jooyeon.application.account.entity.Account;
import lombok.Getter;

@Getter
public class AccountResponseDto {
    private final Long userId;
    private final Long balance;
    private final Long reservedBalance;

    public AccountResponseDto(Account account) {
        this.userId = account.getUserId();
        this.balance = account.getBalance();
        this.reservedBalance = account.getReservedBalance();
    }
}
