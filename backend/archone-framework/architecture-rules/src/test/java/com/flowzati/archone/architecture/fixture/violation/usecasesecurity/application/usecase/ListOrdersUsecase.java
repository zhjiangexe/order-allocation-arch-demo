package com.flowzati.archone.architecture.fixture.violation.usecasesecurity.application.usecase;

/** Usecase 自己讀取登入狀態：從 messaging 或排程呼叫時沒有登入的使用者。 */
public class ListOrdersUsecase {
    public String list() {
        return org.springframework.security.core.context.SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();
    }
}
