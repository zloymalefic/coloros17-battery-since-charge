package io.github.sincecharge;

import java.util.Locale;

/** Texts that the stock app does not have. */
enum Text {
    NO_DATA("No data since the last charge to 100%",
            "Нет данных с последней зарядки до 100 %", "没有自上次充满电以来的数据"),
    DETAILS("Detailed stats", "Подробная статистика", "详细统计"),
    DETAILS_HINT("Forecast, drain rate and charges",
            "Прогноз, скорость расхода и зарядки", "预测、耗电速度和充电记录"),
    HINT_UNTIL("Lasts until %s", "Хватит до %s", "可用至 %s"),
    BACK("Back", "Назад", "返回"),
    FORECAST("Forecast at your pace", "Прогноз при вашем темпе", "按当前使用习惯预测"),
    SCREEN_LEFT("of screen time left if used without a break",
            "экрана осталось, если пользоваться без перерыва", "连续亮屏剩余时间"),
    UNTIL("Until %s", "До %s", "至 %s"),
    LASTS("the battery lasts with normal use", "хватит в обычном режиме", "正常使用可持续到"),
    PER_CHARGE("A full charge gives about %s of screen time.",
            "Полный заряд даёт около %s экрана.", "充满一次约可亮屏 %s。"),
    UNPLUGGED("If you unplug the charger now.", "Если отключить зарядку сейчас.",
            "以现在拔掉充电器计算。"),
    TOO_EARLY("Too early to tell. The numbers appear after about 2 hours and 5% of use.",
            "Пока рано. Цифры появятся примерно через 2 часа работы и 5 % расхода.",
            "数据还不够。使用约 2 小时并耗电 5% 后显示。"),
    SPEED("Drain rate: where %s went", "Скорость расхода: куда ушли %s", "耗电速度：%s 用在哪里"),
    SPEED_EMPTY("Drain rate", "Скорость расхода", "耗电速度"),
    NEED_IDLE("Needs about 2 hours with the screen off to compare.",
            "Для сравнения нужно около 2 часов с выключенным экраном.",
            "需要约 2 小时熄屏时间才能比较。"),
    DAY_SCREEN("day, screen on", "днём с экраном", "白天亮屏"),
    DAY_IDLE("day, screen off", "днём без экрана", "白天熄屏"),
    NIGHT("night, 0:00–7:00", "ночью, 0:00–7:00", "夜间 0:00–7:00"),
    PER_HOUR("%s/h", "%s/ч", "%s/时"),
    ESTIMATE("An estimate from the battery level every half hour.",
            "Оценка по уровню заряда каждые полчаса.", "根据每半小时的电量估算。"),
    CHARGES("Recent charges", "История зарядок", "充电记录"),
    NO_CHARGES("No charges in the history yet.", "В истории пока нет зарядок.", "暂无充电记录。"),
    ONGOING("charging now", "идёт зарядка", "正在充电"),
    HALF_HOUR("Times are accurate to half an hour.", "Время с точностью до получаса.",
            "时间精确到半小时。"),
    ON_SCREEN("on screen", "на экране", "前台"),
    BACKGROUND("in background", "в фоне", "后台"),
    IN_BACKGROUND("background %s", "фон %s", "后台 %s"),
    PALE("Pale bars: forecast", "Светлые столбцы: прогноз", "浅色：预测");

    private final String en;
    private final String ru;
    private final String zh;

    Text(String en, String ru, String zh) {
        this.en = en;
        this.ru = ru;
        this.zh = zh;
    }

    String get(Object... args) {
        String language = Locale.getDefault().getLanguage();
        String text = language.equals("ru") ? ru : language.equals("zh") ? zh : en;
        return args.length == 0 ? text : String.format(text, args);
    }
}
