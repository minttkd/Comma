package com.shimpyo.app.core;

import com.shimpyo.app.core.Enums.Decision;
import com.shimpyo.app.core.Enums.Intensity;
import com.shimpyo.app.core.Enums.Judgment;
import com.shimpyo.app.core.Enums.TargetApp;
import com.shimpyo.app.core.Enums.Trigger;
import com.shimpyo.app.core.Question.Chip;
import com.shimpyo.app.core.TriggerEngine.Evaluation;

import java.util.ArrayList;
import java.util.List;

/**
 * AI가 없거나 늦을 때 쓰는 기본 질문 (REQ-8-3, 8-5).
 * 숫자는 계산값만 쓰고, 판단·훈계 표현은 쓰지 않는다.
 */
public final class QuestionTemplates {
    private QuestionTemplates() {}

    /** 과거 기록에서 뽑은 질문 재료. */
    public static class History {
        /** 같은 앱에서 '후회돼요'라고 답한 최근 결제 제목 (없으면 null). */
        public String regretTitle;
        /** 이번 주기 같은 앱 결제 횟수 (이번 결제 제외). */
        public int sameAppCount;
        /** '습관처럼 시켰어요'를 고른 적이 있는지. */
        public boolean habitChosen;
        /** 지난달 돌아보기에서 줄이기로 한 결제 중 이번 결제에 해당하는 것 (없으면 null). */
        public String reduceLabel;
        /** 그 결심의 기준 달 이름 ("10월"). */
        public String reduceMonth;
        public long reduceLastSum, reduceThisSum;
        public int reduceLastCount, reduceThisCount;
        /** 지금 하려는 결제 금액 (결심한 지출에 이번 결제까지 더해 많이 쓴 편인지 볼 때). */
        public long reducePayAmount;
    }

    /** 받침이 있으면 "은", 없으면 "는". */
    static String eunNeun(String word) {
        String r = eulReul(word);
        return r.equals("을") ? "은" : r.equals("를") ? "는" : "은(는)";
    }

    /** 받침이 있으면 "을", 없으면 "를". */
    static String eulReul(String word) {
        if (word == null || word.isEmpty()) return "을(를)";
        char c = word.charAt(word.length() - 1);
        if (c < 0xAC00 || c > 0xD7A3) return "을(를)";
        return (c - 0xAC00) % 28 == 0 ? "를" : "을";
    }

    /** "10월 회고에서 배달 음식 지출을 줄이기로 하셨어요. 10월엔 79,000원, 이 결제까지 하면 이번 달 41,000원이에요." */
    public static String reduceSentence(History h) {
        if (h == null || h.reduceLabel == null) return "";
        if (!reduceSpentMuch(h)) return reduceDecided(h); // 아직 많이 안 썼으면 결심 한 줄만 (질문을 짧게)
        boolean late = "야식".equals(h.reduceLabel);
        String before = late ? h.reduceLastCount + "번 · " + Money.won(h.reduceLastSum) : Money.won(h.reduceLastSum);
        long with = h.reduceThisSum + h.reducePayAmount;
        String after = late ? (h.reduceThisCount + 1) + "번 · " + Money.won(with) : Money.won(with);
        return reduceDecided(h) + " " + h.reduceMonth + "엔 " + before + ", 이 결제까지 하면 이번 달 " + after + "이에요.";
    }

    /** 이번 결제까지 더하면 지난달(기준 달)의 절반 이상을 쓰게 되는지 — 그럴 때만 금액까지 말한다. */
    public static boolean reduceSpentMuch(History h) {
        if (h == null || h.reduceLabel == null) return false;
        if ("야식".equals(h.reduceLabel)) return h.reduceLastCount > 0 && (h.reduceThisCount + 1) * 2 >= h.reduceLastCount;
        return h.reduceLastSum > 0 && (h.reduceThisSum + h.reducePayAmount) * 2 >= h.reduceLastSum;
    }

    /** "10월 회고에서 배달 음식 지출을 줄이기로 하셨어요." */
    public static String reduceDecided(History h) {
        return h.reduceMonth + " 회고에서 " + h.reduceLabel + " 지출을 줄이기로 하셨어요.";
    }

    // ------------------------------------------------------------ 가벼움

    public static String lightHeadline(Evaluation e, PaymentAttempt a) {
        if (e.has(Trigger.LATE_NIGHT) && e.onlyPattern())
            return "이번 주 " + ordinal(e.lateCountNow) + " 야식이에요 · " + e.lateCountNow + "번 합계 " + Money.won(e.lateSumNow);
        if (e.has(Trigger.FIN_RISK) && a.judgment == Judgment.NEED && a.app != TargetApp.BAEMIN)
            return "필요한 소비지만 결제하면 오늘 한도를 넘어요.";
        if (e.has(Trigger.BINGE))
            return "1시간 안에 " + ordinal(e.bingeCountNow) + " 결제예요.";
        if (e.has(Trigger.HIGH_AMOUNT))
            return Money.won(a.amount) + ", 큰 금액 결제예요.";
        if (e.has(Trigger.FIN_RISK))
            return "결제하면 오늘 한도를 " + Money.won(e.overLimit) + " 넘어요.";
        return "잠깐 이유만 골라 주세요.";
    }

    public static List<String> lightChips(Evaluation e, PaymentAttempt a) {
        List<String> c = new ArrayList<>();
        if (e.has(Trigger.LATE_NIGHT) && e.onlyPattern()) {
            c.add("끼니 대신이에요");
            c.add("습관처럼 시켰어요");
            c.add("공부하느라요");
            c.add("약속이 있어요");
        } else if (a.app == TargetApp.BAEMIN) {
            c.add("끼니 대신이에요");
            c.add("약속이 있어요");
            c.add("습관처럼 시켰어요");
            c.add("그냥 먹고 싶어요");
        } else if (a.isFood && a.judgment == Judgment.NEED) {
            c.add("한 달치 장보기예요");
            c.add("다 떨어졌어요");
            c.add("약속이 있어요");
            c.add("그냥 사고 싶어요");
        } else {
            c.add("다 떨어졌어요");
            c.add("선물이에요");
            c.add("약속이 있어요");
            c.add("그냥 사고 싶어요");
        }
        return c;
    }

    // ------------------------------------------------------------ 보통·강함

    /** 방금 멈춘 뒤 다시 결제를 시도했을 때 첫 화면에 붙이는 한 줄. 훈계 없이 사실과 질문만 쓴다. */
    public static String retryLine(TargetApp app) {
        return app == TargetApp.BAEMIN
                ? "아까는 멈추셨어요. 다시 주문하려는 이유가 있나요?"
                : "아까는 멈추셨어요. 다시 결제하려는 이유가 있나요?";
    }

    /** 결정 직전 사실 한 줄 (AI가 쓰지 않는 계산값). */
    public static String factLine(Evaluation e, PaymentAttempt a) {
        String amt = Money.won(a.amount);
        if (e.intensity == Intensity.STRONG) {
            if (e.remainingAfter > 0) return amt + " · 결제하면 급여일까지 하루 약 " + Money.won(e.dailyAfter);
            return amt + " · 결제하면 이번 달 여윳돈 " + Money.won(e.remainingAfter);
        }
        String s;
        if (e.has(Trigger.FIN_RISK)) s = amt + " · 오늘 한도 " + Money.won(e.overLimit) + " 초과";
        else s = amt + " · 오늘 남은 돈 " + Money.won(Math.max(0, e.budget.available));
        if (e.has(Trigger.LATE_NIGHT)) s += " · 이번 주 야식 " + e.lateCountNow + "번째";
        return s;
    }

    static String verb(PaymentAttempt a) {
        return a.app == TargetApp.BAEMIN ? "시킬까요" : "살까요";
    }

    static String ordinal(int n) {
        String[] k = {"", "첫 번째", "두 번째", "세 번째", "네 번째", "다섯 번째", "여섯 번째", "일곱 번째", "여덟 번째", "아홉 번째", "열 번째"};
        return n >= 0 && n < k.length ? k[n] : n + "번째";
    }

    /** index번째(0부터) 질문의 유형. */
    public static String typeFor(Evaluation e, int index) {
        int total = e.intensity.questions;
        if (total == 2) {
            if (index == 0) return "필요vs욕구";
            return e.has(Trigger.LATE_NIGHT) ? "패턴" : "시점";
        }
        if (index == 0) return "필요vs욕구";
        if (index == 1) return "과거 연결";
        return "미래의 나";
    }

    /** 첫 질문 앞에 붙이는 "이 결제면 오늘 한도를 17,000원 넘어요. " (재정 위험일 때만). */
    public static String limitPrefix(Evaluation e) {
        if (!e.has(Trigger.FIN_RISK)) return "";
        return "이 결제면 오늘 한도를 " + Money.won(e.overLimit) + " 넘어요. ";
    }

    public static Question build(Evaluation e, PaymentAttempt a, int index, History h) {
        String type = typeFor(e, index);
        int total = e.intensity.questions;
        boolean last = index == total - 1;
        boolean baemin = a.app == TargetApp.BAEMIN;
        String item = a.shortTitle();

        Question q;
        switch (type) {
            case "필요vs욕구": {
                String prefix = limitPrefix(e);
                if (baemin) {
                    if (e.intensity == Intensity.STRONG && e.has(Trigger.HIGH_AMOUNT)) {
                        q = new Question(type, prefix + Money.won(a.amount) + "짜리 주문이에요. 오늘 특별한 날이에요?",
                                new Chip("특별한 날이에요"), new Chip("그냥 먹고 싶어요"), new Chip("잘 모르겠어요"));
                    } else {
                        q = new Question(type, prefix + "지금 끼니 대신인 거예요, 그냥 당기는 거예요?",
                                new Chip("끼니 대신이에요"), new Chip("그냥 당겨요"), new Chip("잘 모르겠어요"));
                    }
                } else if (a.judgment == Judgment.NEED) {
                    q = new Question(type, prefix + "지금 쓰던 건 어떤 상태예요?",
                            new Chip("다 떨어졌어요"), new Chip("아직 조금 있어요"), new Chip("잘 모르겠어요"));
                } else if (a.app == TargetApp.MUSINSA) {
                    q = new Question(type, prefix + "가진 게 없어서예요, 마음에 들어서예요?",
                            new Chip("없어서요"), new Chip("마음에 들어서요"), new Chip("둘 다예요"));
                } else {
                    q = new Question(type, prefix + "지금 이게 필요한 거예요, 갖고 싶은 거예요?",
                            new Chip("필요해요"), new Chip("갖고 싶어요"), new Chip("둘 다예요"));
                }
                break;
            }
            case "시점": {
                String head = e.has(Trigger.FIN_RISK) ? "" : "오늘 안 사면 어떤 일이 생겨요? ";
                if (h != null && h.reduceLabel != null) head = reduceSentence(h) + " "; // 지난달 결심을 먼저 짚는다
                q = new Question(type, head + (baemin ? "주말까지 미뤄도 괜찮을까요?" : "다음에 사도 괜찮을까요?"),
                        new Chip(baemin ? "주말도 괜찮아요" : "다음에 살게요", Decision.STOP),
                        new Chip(baemin ? "오늘 먹을래요" : "지금 필요해요", Decision.BUY),
                        new Chip("잘 모르겠어요"));
                break;
            }
            case "패턴": {
                String lead = h != null && h.reduceLabel != null ? reduceSentence(h) : "이번 주 " + ordinal(e.lateCountNow) + " 야식이에요.";
                q = new Question(type, lead + " 주말로 미뤄볼까요?",
                        new Chip("주말로 미룰게요", Decision.STOP),
                        new Chip("오늘 먹을래요", Decision.BUY),
                        new Chip("잘 모르겠어요"));
                break;
            }
            case "과거 연결": {
                String text;
                if (h != null && h.regretTitle != null && h.reduceLabel != null)
                    text = "지난번 산 " + h.regretTitle + eunNeun(h.regretTitle) + " '후회돼요'라고 하셨고, "
                            + h.reduceMonth + " 회고에서 " + h.reduceLabel + " 지출을 줄이기로 하셨어요. 이번엔 뭐가 다를까요?";
                else if (h != null && h.regretTitle != null)
                    text = "지난번 산 " + h.regretTitle + eunNeun(h.regretTitle) + " '후회돼요'라고 하셨어요. 이번엔 뭐가 다를까요?";
                else if (h != null && h.reduceLabel != null)
                    text = reduceSentence(h) + " 이번엔 뭐가 다를까요?";
                else if (e.has(Trigger.LATE_NIGHT) && h != null && h.habitChosen)
                    text = "지난번 야식 때 '습관처럼 시켰어요'를 골랐어요. 오늘은 뭐가 달라요?";
                else if (h != null && h.sameAppCount >= 2)
                    text = "이번 달 " + a.app.label + "에서 벌써 " + h.sameAppCount + "번 결제했어요. 이번엔 뭐가 다를까요?";
                else if (e.zeroOrBelow)
                    text = "급여일까지 " + e.budget.daysLeft + "일 남았어요. 남은 기간을 어떻게 보낼 계획이에요?";
                else
                    text = "일주일 뒤의 나는 이 결제를 어떻게 생각할 것 같아요?";
                q = new Question(type, text);
                q.requireInput = true;
                break;
            }
            default: { // 미래의 나
                String text = e.remainingAfter > 0
                        ? "결제하면 급여일까지 하루 약 " + Money.won(e.dailyAfter) + "으로 지내야 해요. 그래도 지금 " + verb(a) + "?"
                        : "결제하면 이번 달 여윳돈이 " + Money.won(e.remainingAfter) + "이 돼요. 그래도 지금 " + verb(a) + "?";
                q = new Question("미래의 나", text,
                        new Chip("다음으로 미룰게요", Decision.STOP),
                        new Chip(baemin ? "그래도 시킬래요" : "그래도 살래요", Decision.BUY),
                        new Chip("잘 모르겠어요"));
            }
        }
        if (last) ensureDecisionChips(q, baemin);
        return q;
    }

    /** 마지막 질문에는 결정을 담은 칩(미루기·사기)이 있어야 한다. */
    public static void ensureDecisionChips(Question q, boolean baemin) {
        if (q.requireInput) return;
        boolean hasStop = false, hasBuy = false;
        for (Chip c : q.chips) {
            if (c.decision == Decision.STOP) hasStop = true;
            if (c.decision == Decision.BUY) hasBuy = true;
        }
        if (!hasStop) q.chips.add(new Chip("이번엔 미룰게요", Decision.STOP));
        if (!hasBuy) q.chips.add(new Chip(baemin ? "그래도 시킬래요" : "그래도 살래요", Decision.BUY));
    }

    /**
     * 결정 단계의 "내 답 정리 + 추천 방향" 기본 문장 (AI가 없거나 늦을 때). [0]=정리, [1]=추천.
     * 정리는 답을 따옴표로 늘어놓지 않고, 질문에 비추어 그 답이 무슨 뜻인지 풀어 쓴다
     * (예: "그냥 당겨서 시키고, 미룰지는 아직 모르겠다고 하셨어요."). 결정 화면이 길지 않게 짧게 쓴다.
     * 추천은 오늘 한도·여윳돈 같은 계산값만 근거로 삼고, 결정은 사용자에게 남긴다.
     */
    public static String[] fallbackSummary(Evaluation e, PaymentAttempt a, List<Question> questions, List<String> answers) {
        List<String[]> parts = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            Question q = questions != null && i < questions.size() ? questions.get(i) : null;
            parts.add(meaning(q, answers.get(i), a));
        }
        String summary;
        if (parts.isEmpty()) summary = "아직 답이 없어요.";
        else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                boolean last = i == parts.size() - 1;
                if (i > 0) sb.append(", ");
                sb.append(last ? parts.get(i)[1] : parts.get(i)[0]);
            }
            summary = sb + ".";
        }
        String advice;
        if (e.has(Trigger.FIN_RISK) && e.overLimit > 0) {
            advice = "오늘 한도를 " + Money.won(e.overLimit) + " 넘어요. 내일로 미루는 건 어때요?";
        } else if (e.zeroOrBelow || e.remainingAfter <= 0) {
            advice = "이번 달 여윳돈이 빠듯해요. 꼭 필요한 게 아니면 미루는 건 어때요?";
        } else {
            advice = "오늘 한도 안이에요. 확신이 없으면 하루만 미뤄 봐도 좋아요.";
        }
        return new String[]{summary, advice};
    }

    /** 질문 없이 답만 있을 때 (예전 호출). */
    public static String[] fallbackSummary(Evaluation e, PaymentAttempt a, List<String> answers) {
        return fallbackSummary(e, a, null, answers);
    }

    /** 답 하나가 그 질문에서 무슨 뜻인지: [0] 이어지는 꼴("…고"), [1] 끝맺는 꼴("…요"). */
    static String[] meaning(Question q, String answer, PaymentAttempt a) {
        // 짧게: [이어 쓸 때, 끝낼 때]. 예) "그냥 당겨서 시키고, 미룰지는 아직 모르겠다고 하셨어요."
        String t = answer == null ? "" : answer.trim();
        boolean baemin = a != null && a.app == TargetApp.BAEMIN;
        String type = q == null ? "" : q.type;
        switch (t) {
            case "끼니 대신이에요": return new String[]{"끼니 대신이고", "끼니 대신이라고 하셨어요"};
            case "그냥 당겨요": return new String[]{"그냥 당겨서 시키고", "그냥 당겨서 시킨다고 하셨어요"};
            case "특별한 날이에요": return new String[]{"오늘은 특별한 날이고", "오늘은 특별한 날이라고 하셨어요"};
            case "그냥 먹고 싶어요": return new String[]{"그냥 먹고 싶고", "그냥 먹고 싶다고 하셨어요"};
            case "다 떨어졌어요": return new String[]{"쓰던 게 다 떨어졌고", "쓰던 게 다 떨어졌다고 하셨어요"};
            case "아직 조금 있어요": return new String[]{"쓰던 게 아직 남았고", "쓰던 게 아직 남았다고 하셨어요"};
            case "없어서요": return new String[]{"없어서 사려는 거고", "없어서 사려는 거라고 하셨어요"};
            case "마음에 들어서요": return new String[]{"필요보다 마음에 들어서고", "필요보다 마음에 들어서라고 하셨어요"};
            case "둘 다예요": return new String[]{"필요하고 마음에도 들고", "필요하고 마음에도 든다고 하셨어요"};
            case "필요해요": return new String[]{"필요해서고", "필요하다고 하셨어요"};
            case "갖고 싶어요": return new String[]{"필요보다 갖고 싶어서고", "필요보다 갖고 싶다고 하셨어요"};
            case "잘 모르겠어요":
                switch (type) {
                    case "필요vs욕구": return new String[]{"이유는 아직 모르겠고", "이유는 아직 모르겠다고 하셨어요"};
                    case "시점":
                    case "패턴": return new String[]{"미룰지는 아직 모르겠고", "미룰지는 아직 모르겠다고 하셨어요"};
                    case "미래의 나": {
                        String v = baemin ? "시킬지는" : "살지는";
                        return new String[]{"지금 " + v + " 아직 모르겠고", "지금 " + v + " 아직 모르겠다고 하셨어요"};
                    }
                    default: return new String[]{"아직 마음을 못 정했고", "아직 마음을 못 정했다고 하셨어요"};
                }
            default:
                break;
        }
        // 직접 쓴 답은 그 말을 그대로 옮긴다
        return new String[]{"'" + t + "'라고 하셨고", "'" + t + "'라고 하셨어요"};
    }

    /** 직접 입력한 답에서 결정을 추정한다 (마지막 질문용). */
    public static Decision decisionFromText(String text) {
        if (text == null) return Decision.NONE;
        String t = text.replace(" ", "");
        String[] stop = {"미룰", "미루", "안살", "안시킬", "그만", "참을", "다음에", "주말에", "안먹", "취소"};
        String[] buy = {"살래", "살게", "시킬래", "시킬게", "먹을래", "먹을게", "지금살", "그래도살", "결제할"};
        for (String s : stop) if (t.contains(s)) return Decision.STOP;
        for (String s : buy) if (t.contains(s)) return Decision.BUY;
        return Decision.NONE;
    }
}
