package com.zeyn.pixelbattle;

final class Hero {
    final String name, weapon, skill;
    final int hp;
    final float speed, jump, atkCd, skillCd;
    final int hat;            // 0 none, 1 crest, 2 wizard, 3 cap, 4 headband, 5 horns, 6 hardhat, 7 goggles, 8 santa
    final int cH, cT, cA, cP, cB;

    private Hero(String name, int hp, float speed, float jump, float atkCd, float skillCd,
                 int hat, int cH, int cT, int cA, int cP, int cB, String weapon, String skill) {
        this.name = name;
        this.hp = hp;
        this.speed = speed;
        this.jump = jump;
        this.atkCd = atkCd;
        this.skillCd = skillCd;
        this.hat = hat;
        this.cH = cH;
        this.cT = cT;
        this.cA = cA;
        this.cP = cP;
        this.cB = cB;
        this.weapon = weapon;
        this.skill = skill;
    }

    static final int SKIN = 0xFFF2C9A0;

    static final Hero[] ALL = {
            new Hero("Рыцарь Рик", 120, 6.0f, 14.5f, 0.45f, 8f, 1,
                    0xFFB8C0D0, 0xFF3A5FCD, 0xFFB8C0D0, 0xFF2B3A67, 0xFF555566,
                    "Меч: быстрый удар перед собой", "Щит: 2 секунды не получает урон"),
            new Hero("Лучница Лис", 85, 7.0f, 15f, 0.5f, 7f, 0,
                    0xFFC8501E, 0xFF2E8B57, 0xFF6B4423, 0xFF5C4033, 0xFF3B2A1A,
                    "Лук: стрела летит дугой", "Залп: веер из пяти стрел"),
            new Hero("Маг Искра", 80, 6.2f, 14.5f, 0.7f, 8f, 2,
                    0xFF7A2BBF, 0xFF7A2BBF, 0xFFFFC400, 0xFF3B1A5A, 0xFF2A1240,
                    "Огненный шар: взрыв ломает блоки", "Нова: взрыв вокруг себя"),
            new Hero("Охотник Дробь", 110, 6.2f, 14f, 0.9f, 6f, 3,
                    0xFF6B4A2B, 0xFFB5651D, 0xFF8A5A2B, 0xFF3E3E3E, 0xFF222222,
                    "Дробовик: пять дробин веером", "Рывок назад с выстрелом"),
            new Hero("Ниндзя Тень", 75, 8.0f, 16f, 0.35f, 5f, 4,
                    0xFF1E1E28, 0xFF2A2A36, 0xFFD03030, 0xFF1E1E28, 0xFF111118,
                    "Сюрикены: два быстрых броска", "Телепорт вперёд на 6 клеток"),
            new Hero("Громила Глыба", 170, 4.8f, 13f, 0.9f, 9f, 5,
                    0xFF444444, 0xFFA03020, 0xFFE0A070, 0xFF55402A, 0xFF2A2A2A,
                    "Молот: мощный удар с отбросом", "Ударная волна: ломает блоки и бьёт вокруг"),
            new Hero("Подрывник Бах", 95, 6.5f, 14.5f, 1.0f, 6f, 6,
                    0xFFE0C020, 0xFFFF8C00, 0xFF333333, 0xFF2F4F4F, 0xFF222222,
                    "Гранаты: взрываются и ломают блоки", "Мина: взрывается рядом с врагом"),
            new Hero("Снайпер Глаз", 70, 5.8f, 14f, 1.3f, 10f, 3,
                    0xFF2F5D3A, 0xFF4B6B3A, 0xFF2F4F2F, 0xFF3A4A2A, 0xFF1F2A1A,
                    "Винтовка: быстрая мощная пуля", "Бронебой: пули пробивают блоки 4 секунды"),
            new Hero("Знахарка Мята", 90, 6.8f, 14.5f, 0.6f, 10f, 0,
                    0xFF3CB371, 0xFFEEEEEE, 0xFF3CB371, 0xFFDDDDDD, 0xFF8B6F47,
                    "Ядовитый плевок: урон со временем", "Исцеление: +35 здоровья"),
            new Hero("Строитель Кирка", 130, 6.0f, 14.5f, 0.3f, 6f, 7,
                    0xFF8B5A2B, 0xFF1E5AA8, 0xFFE8D8A0, 0xFF1E5AA8, 0xFF5A3A1A,
                    "Кирка: быстрый удар и копание", "Стена: три блока перед собой"),
            new Hero("Дед Мороз", 115, 5.8f, 14.5f, 0.7f, 9f, 8,
                    0xFFF5F5F5, 0xFFD02020, 0xFFF5F5F5, 0xFFB01818, 0xFF3A2A1A,
                    "Ледяной посох: звезда замедляет врага", "Метель: холод вокруг бьёт и замедляет врага"),
    };
}
