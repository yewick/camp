package com.camp.resource.application.port;

/** 到期提醒用例端口：由 bootstrap 的定时任务触发，实现类为 ResourceAppService。 */
public interface ExpiryReminderPort {

    /** 临期资源提醒负责人，返回本次提醒的资源数量。 */
    int remindExpiring();
}
