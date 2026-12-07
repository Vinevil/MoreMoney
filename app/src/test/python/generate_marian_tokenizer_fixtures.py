"""Regenerate the JVM tokenizer reference from the packaged local SentencePiece models.

Run with transformers==4.47.1 and sentencepiece==0.2.0 installed.
"""

import json
from pathlib import Path

from transformers import MarianTokenizer


EXAMPLES = [
    ("日本旅行账本", "Japan travel ledger"),
    ("宠物猫粮", "Pet cat food"),
    ("招商银行储蓄卡", "China Merchants Bank debit card"),
    ("生椰拿铁", "Coconut latte"),
    ("地铁公交", "Metro and bus"),
    ("电子账单", "Electronic statement"),
    ("副业项目", "Side Hustle Project"),
    ("宠物医院", "Pet Hospital"),
    ("银行卡手续费", "Debit card fees"),
    ("周末和朋友一起去吃火锅买奶茶", "I had hotpot and bought bubble tea with friends this weekend."),
    ("打车去火车站出差报销", "I took a taxi to the train station and filed a travel reimbursement."),
    ("上班前买了咖啡和早餐", "Bought coffee and breakfast before work"),
    ("昨天下午我在便利店买了水果、牛奶和面包", "I picked up fruit, milk and bread at the convenience store yesterday afternoon."),
    ("这个月房租和电费自动从储蓄账户扣款", "Rent and electricity are paid automatically from my savings account this month."),
    ("已付订金，剩余费用将在下周一刷卡支付。", "I paid the deposit, and will pay the balance by card next Monday."),
    ("下周团队聚餐暂定在周五晚上，请保存已付款发票。", "Dinner with the team is tentatively on Friday evening. Please keep the paid invoice."),
    ("　测试\t多空格　与全角金额￥１２３．５０。　", "  Cafe\u0301\tand full-width ＄１２３．５０  "),
    ("夜宵🍵🧋到账，返现２３元", "Late snack 🍵🧋 with £5 cash back"),
    ("#周末 出行费用 交通卡充值", "#Weekend travel and transit card top-up"),
    ("给朋友的礼物，不要计入我的日常预算。", "A gift for a friend that should be kept out of my daily budget."),
]


def main():
    test_dir = Path(__file__).resolve().parents[1]
    asset_dir = test_dir.parent / "main" / "assets" / "nmt"
    results = {}
    for direction in ("zh_en", "en_zh"):
        model = asset_dir / direction
        tokenizer = MarianTokenizer(
            source_spm=str(model / "source.spm"),
            target_spm=str(model / "target.spm"),
            vocab=str(model / "vocab.json"),
        )
        results[direction] = []
        for chinese, english in EXAMPLES:
            source, target = (chinese, english) if direction == "zh_en" else (english, chinese)
            output_ids = [tokenizer.pad_token_id] + tokenizer(text_target=target)["input_ids"]
            results[direction].append({
                "text": source,
                "inputIds": tokenizer(source)["input_ids"],
                "outputIds": output_ids,
                "decoded": tokenizer.decode(output_ids, skip_special_tokens=True, clean_up_tokenization_spaces=False),
            })
    destination = test_dir / "resources" / "marian_tokenizer_reference.json"
    destination.parent.mkdir(exist_ok=True)
    destination.write_text(json.dumps(results, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
