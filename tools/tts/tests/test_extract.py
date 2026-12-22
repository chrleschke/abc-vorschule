import json

from ttskit.extract import (FIELD_TO_PROFILE, extract_items, profile_for_item,
                            reads_as_bare_sentence)
from ttskit.models import Item
from ttskit.paths import Paths

#: Der echte Content-Pack der App — für Tests, die gegen die tatsächlich
#: reichweitigen Atome prüfen, statt gegen die Mini-Fixture.
CONTENT_DIR = Paths().content_dir


def test_extracts_every_authored_string(content_dir):
    items = extract_items(content_dir)
    ids = [i.id for i in items]

    # atoms.json, sentences.json, finales.json
    assert "atom:maus:lemma" in ids
    assert "atom:letter-m:lemma" in ids
    assert "sentence:s-mama:tts" in ids
    assert "finale:f-l01:tts" in ids

    # tasks.json: task-level phonemeTts, then per-round fields
    assert "task:l01-t1:phonemeTts" in ids
    assert "task:l01-t1:round:0:promptTts" in ids
    assert "task:l01-t1:round:0:missTts" in ids
    assert "task:l01-t1:round:1:promptTts" in ids
    assert "task:l01-t2:round:0:rewardTts" in ids
    assert "task:l01-t3:round:0:stretchTts" in ids

    assert len(ids) == len(set(ids)), "item ids must be unique"


def test_carries_text_field_and_source(content_dir):
    by_id = {i.id: i for i in extract_items(content_dir)}

    maus = by_id["atom:maus:lemma"]
    assert maus.text == "Maus"
    assert maus.field == "lemma"
    assert maus.source == "atoms.json"

    prompt = by_id["task:l01-t1:round:0:promptTts"]
    assert prompt.text == "Finde alle Buchstaben - M - im Wort - Maus."
    assert prompt.field == "promptTts"
    assert prompt.source == "tasks.json"


def test_distinguishes_sentence_and_finale_fields(content_dir):
    by_id = {i.id: i for i in extract_items(content_dir)}
    # Both live in a JSON field literally named "tts", but they need
    # different profiles, so the logical field name must differ.
    assert by_id["sentence:s-mama:tts"].field == "sentenceTts"
    assert by_id["finale:f-l01:tts"].field == "finaleTts"


def test_maps_lesson_via_task_ids_and_finale_id(content_dir):
    by_id = {i.id: i for i in extract_items(content_dir)}
    assert by_id["task:l01-t1:round:0:promptTts"].lesson == "l01"
    assert by_id["finale:f-l01:tts"].lesson == "l01"
    # Atoms and sentences are shared across lessons — no single owner.
    assert by_id["atom:maus:lemma"].lesson is None
    assert by_id["sentence:s-mama:tts"].lesson is None


def test_every_field_has_a_profile(content_dir):
    for item in extract_items(content_dir):
        assert item.field in FIELD_TO_PROFILE, f"no profile for field {item.field}"


def test_sound_pair_graphemes_are_parsed_from_the_kotlin_table():
    from ttskit.extract import sound_pair_graphemes
    from ttskit.paths import Paths

    graphemes = sound_pair_graphemes(Paths().sound_pairs_kt)
    assert len(graphemes) >= 20
    assert {"S", "Sch", "St", "Sp", "Ei", "Ö"} <= graphemes
    displays = {a["display"] for a in json.loads((CONTENT_DIR / "atoms.json").read_text())["atoms"]
                if a.get("kind") == "letter"}
    assert graphemes <= displays, graphemes - displays


def test_sound_pair_graphemes_reject_an_unparseable_file(tmp_path):
    import pytest
    from ttskit.extract import sound_pair_graphemes

    broken = tmp_path / "SoundPairs.kt"
    broken.write_text("object SoundPairs {}", encoding="utf-8")
    with pytest.raises(ValueError, match="SoundPair"):
        sound_pair_graphemes(broken)


def test_monster_items_carry_the_lemma_for_sound_pair_graphemes_only(content_dir):
    from ttskit.extract import FIELD_TO_PROFILE, profile_for_item

    by_id = {i.id: i for i in extract_items(content_dir, monster_graphemes={"M"})}
    item = by_id["atom:letter-m:monsterSound"]
    assert item.text == "M"
    assert item.field == "monsterSoundTts"
    assert item.label == "M (Monster-Laut)"
    assert profile_for_item(item) == "monster"
    assert FIELD_TO_PROFILE["monsterSoundTts"] == "monster"
    assert "soundTts" not in FIELD_TO_PROFILE
    # Ohne Grapheme kein Monster-Item — und Wort-Atome nie.
    assert "atom:letter-m:monsterSound" not in {i.id for i in extract_items(content_dir)}
    assert "atom:maus:monsterSound" not in {
        i.id for i in extract_items(content_dir, monster_graphemes={"M", "Maus"})}


def test_stretch_and_phoneme_share_the_phoneme_profile():
    assert FIELD_TO_PROFILE["stretchTts"] == "phoneme"
    assert FIELD_TO_PROFILE["phonemeTts"] == "phoneme"


def test_letter_and_syllable_lemmas_use_phoneme_profile(content_dir):
    by_id = {i.id: i for i in extract_items(content_dir)}
    assert profile_for_item(by_id["atom:letter-m:lemma"]) == "phoneme"
    assert by_id["atom:letter-m:lemma"].atom_kind == "letter"
    assert profile_for_item(by_id["atom:maus:lemma"]) == "word"
    assert by_id["atom:maus:lemma"].atom_kind == "word"


def test_extra_strings_support_prompt_field(content_dir):
    extra = {"version": 1, "strings": [
        {"id": "huntPromptLetter", "text": "Finde alle Buchstaben",
         "field": "promptTts", "note": "SymbolHuntDerivation.PromptLetter"},
    ]}
    by_id = {i.id: i for i in extract_items(content_dir, extra_strings=extra)}
    assert by_id["ui:huntPromptLetter"].field == "promptTts"
    assert profile_for_item(by_id["ui:huntPromptLetter"]) == "prompt"


def test_extra_strings_include_detective_intro_phrases(content_dir):
    from ttskit.paths import Paths
    import json

    extra = json.loads(Paths().extra_strings.read_text())
    by_id = {i.id: i for i in extract_items(content_dir, extra_strings=extra)}
    assert by_id["ui:detectivePromptLetter"].text == "Finde den Buchstaben"
    assert by_id["ui:detectivePromptLaut"].text == "Finde den Laut"
    assert by_id["ui:detectivePromptSilbe"].text == "Finde die Silbe"
    for key in ("ui:detectivePromptLetter", "ui:detectivePromptLaut",
                "ui:detectivePromptSilbe"):
        assert by_id[key].field == "promptTts"
        assert profile_for_item(by_id[key]) == "prompt"


def test_extra_strings_become_ui_items(content_dir):
    extra = {"version": 1, "strings": [
        {"id": "genericMiss", "text": "Probiere eine andere Antwort",
         "note": "SessionViewModel.missCueForCurrent()"},
    ]}
    by_id = {i.id: i for i in extract_items(content_dir, extra_strings=extra)}
    assert by_id["ui:genericMiss"].text == "Probiere eine andere Antwort"
    assert by_id["ui:genericMiss"].field == "uiText"
    assert by_id["ui:genericMiss"].source == "extra-strings.json"


def test_blank_text_is_skipped(tmp_path):
    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text(
        '{"atoms": [{"id": "empty", "lemma": "   ", "display": "", "emoji": "", "kind": "word"}]}',
        encoding="utf-8")
    for name in ("sentences.json", "finales.json", "tasks.json", "lessons.json"):
        key = name.removesuffix(".json")
        (d / name).write_text('{"%s": []}' % key, encoding="utf-8")
    assert extract_items(d) == []


def test_blank_text_can_be_collected_for_reporting(tmp_path):
    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text(
        '{"atoms": [{"id": "empty", "lemma": "   ", "display": "", "kind": "word"},'
        ' {"id": "maus", "lemma": "Maus", "display": "Maus", "kind": "word"}]}',
        encoding="utf-8")
    for name in ("sentences.json", "finales.json", "tasks.json", "lessons.json"):
        (d / name).write_text('{"%s": []}' % name.removesuffix(".json"), encoding="utf-8")

    blanks = []
    items = extract_items(d, blanks=blanks)
    assert [i.id for i in items] == ["atom:maus:lemma"]
    assert blanks == ["atom:empty:lemma"]


def test_count_add_rounds_yield_one_task_clip_and_no_sentence(tmp_path):
    """Rechnen spricht „Wie viel ist" + die Aufgabe als ein Clip (MathPromptSpeech)
    — der promptTts-Satz wird nie als Ganzes gesprochen, also auch nicht gerendert,
    und die Antwort ist ein Zahlwort (countingNumber-Clips)."""
    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text(json.dumps({"atoms": []}), encoding="utf-8")
    (d / "tasks.json").write_text(json.dumps({"tasks": [
        {"trainer": "count_add", "id": "l01-t6", "rounds": [
            {"promptTts": "Wie viel ist fünf plus zwanzig?",
             "left": 5, "right": 20, "answer": 25},
            {"promptTts": "Wie viel ist neun minus sechs?",
             "left": 9, "right": 6, "answer": 3, "operation": "subtract"},
            {"promptTts": "Wie viel ist drei mal vier?",
             "left": 3, "right": 4, "answer": 12, "operation": "multiply"},
        ]},
    ]}), encoding="utf-8")
    for name, key in (("sentences.json", "sentences"), ("finales.json", "finales"),
                      ("lessons.json", "lessons")):
        (d / name).write_text(json.dumps({key: []}), encoding="utf-8")

    items = extract_items(d)
    assert [i.text for i in items] == ["fünf plus zwanzig", "neun minus sechs", "drei mal vier"]
    assert {i.field for i in items} == {"mathTaskTts"}
    assert {profile_for_item(i) for i in items} == {"math"}
    assert "spokenAnswerTts" not in FIELD_TO_PROFILE


def test_number_words_match_the_counting_clips():
    """`_number_word` spiegelt GermanNumberWord — dieselben Wörter wie die
    countingNumber-Clips, sonst hörte das Kind in der Aufgabe andere Zahlen."""
    from ttskit.extract import _number_word

    extra = json.loads(Paths().extra_strings.read_text())
    counting = {e["id"]: e["text"] for e in extra["strings"]
                if e["id"].startswith("countingNumber")}
    assert len(counting) == 31
    for n in range(31):
        assert _number_word(n) == counting[f"countingNumber{n:02d}"], n
    assert _number_word(31) == "31"


def test_shipped_math_tasks_are_48_distinct_clips_in_the_math_profile():
    from ttskit.plan import clip_key

    extra = json.loads(Paths().extra_strings.read_text())
    items = extract_items(CONTENT_DIR, extra_strings=extra)
    tasks = [i for i in items if i.field == "mathTaskTts" and i.source == "tasks.json"]
    assert tasks and {profile_for_item(i) for i in tasks} == {"math"}
    assert len({i.text for i in tasks}) == 48
    assert len({clip_key(profile_for_item(i), i.text) for i in tasks}) == 48

    by_id = {i.id: i for i in items}
    intro = by_id["ui:mathPromptIntro"]
    assert intro.text == "Wie viel ist"
    assert profile_for_item(intro) == "math"
    assert not any(i.id.startswith("ui:countingAidCue") for i in items)
    for gone in ("ui:mathPromptPlus", "ui:mathPromptMinus", "ui:mathPromptTimes"):
        assert gone not in by_id


def test_instruction_tts_is_extracted_with_prompt_profile(tmp_path):
    import json

    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text(json.dumps({"atoms": [
        {"id": "oma", "lemma": "Oma", "display": "Oma", "emoji": "👵", "kind": "word"},
        {"id": "mama", "lemma": "Mama", "display": "Mama", "emoji": "👩", "kind": "word"},
    ]}), encoding="utf-8")
    (d / "tasks.json").write_text(json.dumps({"tasks": [
        {"trainer": "sentence_picture", "id": "l01-sp1",
         "instructionTts": "Ordne das richtige Bild zu.",
         "rounds": [{"sentenceTts": "Oma hat Mama gerufen.",
                     "correctAtomIds": ["oma"], "wrongAtomIds": ["mama"]}]},
    ]}), encoding="utf-8")
    for name, key in (("sentences.json", "sentences"), ("finales.json", "finales"),
                      ("lessons.json", "lessons")):
        (d / name).write_text(json.dumps({key: []}), encoding="utf-8")

    items = extract_items(d)
    by_id = {item.id: item for item in items}
    instruction = by_id["task:l01-sp1:instructionTts"]
    assert instruction.text == "Ordne das richtige Bild zu."
    assert profile_for_item(instruction) == "prompt"

    # Der Satz selbst ist eine Aussage, keine Aufgaben-Frage: das prompt-Profil
    # weist ausdrücklich eine fragende Betonung am Satzende an.
    sentence = by_id["task:l01-sp1:round:0:sentenceTts"]
    assert sentence.text == "Oma hat Mama gerufen."
    assert profile_for_item(sentence) == "sentence"
    assert "task:l01-sp1:round:0:promptTts" not in by_id


def test_extra_strings_include_praise_phrases(content_dir):
    from ttskit.paths import Paths
    import json

    extra = json.loads(Paths().extra_strings.read_text())
    by_id = {i.id: i for i in extract_items(content_dir, extra_strings=extra)}
    praise = [i for i in by_id.values()
              if i.source == "extra-strings.json" and i.field == "rewardTts"]
    # Mirrors PraisePhrasesTest.offersThirtyNineDistinctPhrases on the app side.
    assert len(praise) == 39
    assert by_id["ui:praiseSuper"].text == "Super"
    assert profile_for_item(by_id["ui:praiseSuper"]) == "reward"


def test_a_missing_content_file_names_the_file(tmp_path):
    import pytest

    d = tmp_path / "content"
    d.mkdir()
    with pytest.raises(ValueError) as excinfo:
        extract_items(d)
    assert "atoms.json" in str(excinfo.value)


def test_a_content_file_without_its_key_names_the_file_and_the_key(tmp_path):
    import pytest

    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text('{"nope": []}', encoding="utf-8")
    for name in ("sentences.json", "finales.json", "tasks.json", "lessons.json"):
        (d / name).write_text('{"%s": []}' % name.removesuffix(".json"), encoding="utf-8")
    with pytest.raises(ValueError) as excinfo:
        extract_items(d)
    assert "atoms.json" in str(excinfo.value)
    assert "atoms" in str(excinfo.value)


def test_malformed_json_in_a_content_file_names_the_file(tmp_path):
    import pytest

    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text("{ kaputt", encoding="utf-8")
    with pytest.raises(ValueError, match="atoms.json"):
        extract_items(d)


def test_article_speech_mirrors_the_kotlin_rule():
    from ttskit.extract import article_speech

    assert article_speech({"display": "Haus", "gender": "n", "nounClass": "thing"}) == "das Haus"
    assert article_speech({"display": "Maus", "gender": "f", "nounClass": "thing"}) == "die Maus"
    assert article_speech({"display": "Baum", "gender": "m", "nounClass": "thing"}) == "der Baum"
    assert article_speech({"display": "Oma", "gender": "f", "nounClass": "person"}) == "eine Oma"
    assert article_speech({"display": "Opa", "gender": "m", "nounClass": "person"}) == "ein Opa"
    assert article_speech({"display": "Kind", "gender": "n", "nounClass": "person"}) == "das Kind"
    assert article_speech({"display": "Tom", "nounClass": "name"}) == "Tom"
    assert article_speech({"display": "Häuser", "gender": "n", "nounClass": "thing",
                           "articleSpeechOverride": "die Häuser"}) == "die Häuser"
    assert article_speech({"display": "ist"}) is None
    assert article_speech({"display": "Haus", "nounClass": "thing"}) is None

    # Kotlins takeIf { it.isNotBlank() } filtert nur — es trimmt nicht. Ein
    # gültiger Override kommt unverändert zurück, auch mit Rand-Leerzeichen.
    assert article_speech({"display": "Häuser", "gender": "n", "nounClass": "thing",
                           "articleSpeechOverride": " die Häuser "}) == " die Häuser "
    # Ein Nur-Leerzeichen-Override ist blank, also kein Override — Fallback auf
    # die normale Ableitung.
    assert article_speech({"display": "Kind", "gender": "n", "nounClass": "person",
                           "articleSpeechOverride": "   "}) == "das Kind"
    # Ein Nur-Leerzeichen-display ist ebenfalls blank, auch wenn nounClass und
    # gender gesetzt sind.
    assert article_speech({"display": "   ", "gender": "n", "nounClass": "thing"}) is None
    # display selbst wird nicht getrimmt: Rand-Leerzeichen bleiben im
    # zusammengesetzten Sprechtext erhalten.
    assert article_speech({"display": " Haus ", "gender": "n",
                           "nounClass": "thing"}) == "das  Haus "


def test_article_override_beats_the_name_duplicate_check(tmp_path):
    """Die Duplikat-Vermeidung vergleicht Text gegen Text, nicht nounClass gegen "name".

    Ein Name mit Override, der vom display abweicht, ist kein Duplikat und muss
    trotz nounClass == "name" einen eigenen Clip bekommen — sonst hätte die
    Prüfung in extract_items klammheimlich zu einer hartkodierten
    nounClass == "name"-Ausnahme verengt statt zum generischen Textvergleich.
    """
    import json

    d = tmp_path / "content"
    d.mkdir()
    (d / "atoms.json").write_text(json.dumps({"atoms": [
        {"id": "kapitaen", "lemma": "Kapitän", "display": "Kapitän", "emoji": "",
         "kind": "word", "nounClass": "name", "articleSpeechOverride": "Herr Kapitän"},
    ]}), encoding="utf-8")
    (d / "tasks.json").write_text(json.dumps({"tasks": [
        {"trainer": "word_build", "id": "l01-t1", "rounds": [
            {"promptTts": "Baue das Wort Kapitän.", "targetAtomId": "kapitaen",
             "blocks": []},
        ]},
    ]}), encoding="utf-8")
    for name, key in (("sentences.json", "sentences"), ("finales.json", "finales"),
                      ("lessons.json", "lessons")):
        (d / name).write_text(json.dumps({key: []}), encoding="utf-8")

    by_id = {i.id: i for i in extract_items(d)}
    item = by_id["atom:kapitaen:articleTts"]
    assert item.text == "Herr Kapitän"


def test_article_items_cover_only_reachable_atoms():
    items = extract_items(CONTENT_DIR)
    by_id = {i.id: i for i in items if i.field == "articleTts"}

    # word_build-Ziel → Clip
    assert by_id["atom:haus:articleTts"].text == "das Haus"
    # klassifiziert, aber nie vorgesprochen → kein Clip
    assert "atom:banane:articleTts" not in by_id
    # Name: Sprechtext == display, wäre ein Duplikat des word-Clips
    assert "atom:tom:articleTts" not in by_id
    # kein Substantiv
    assert "atom:ich:articleTts" not in by_id
    # Kein Zahlen-Snapshot: die Menge ist genau „erreichbar UND Sprechtext ≠
    # display" — dieselbe Regel, mit der der Extractor sie baut. Eine feste 41
    # rottete mit jedem neuen word_build-Wort (Phase 8 brachte 40 dazu).
    from ttskit.extract import _speech_reachable_atom_ids, article_speech
    atoms = json.loads((CONTENT_DIR / "atoms.json").read_text())["atoms"]
    tasks = json.loads((CONTENT_DIR / "tasks.json").read_text())["tasks"]
    reachable = _speech_reachable_atom_ids(tasks)
    expected = {
        f"atom:{a['id']}:articleTts" for a in atoms
        if a["id"] in reachable
        and article_speech(a) and article_speech(a) != a.get("display")
    }
    assert set(by_id) == expected
    assert len(expected) > 41


def test_article_items_use_the_article_word_profile():
    from ttskit.extract import profile_for_item

    items = [i for i in extract_items(CONTENT_DIR) if i.field == "articleTts"]
    assert items
    assert all(profile_for_item(i) == "article_word" for i in items)

def test_a_sentence_round_prompt_shares_the_clip_of_its_sentence():
    """Der Satz-Architekt spricht seinen Satz, nicht eine Aufgaben-Frage.

    „Tom singt." steht zweimal im Pack: als `tts` am Satz und als `promptTts` der
    Runde, die ihn baut. Landete der Prompt im Profil `prompt`, entstünden zwei
    Renders und zwei Kuratierungen für denselben Wortlaut — und in der App könnte
    nur einer gewinnen, weil `audio/index.json` nach Text schlüsselt.
    """
    from ttskit.extract import profile_for_item, reads_as_bare_sentence

    items = extract_items(CONTENT_DIR)
    by_id = {i.id: i for i in items}

    prompt = by_id["task:l21-t9:round:1:promptTts"]
    assert prompt.text == "Tom singt."
    assert profile_for_item(prompt) == "sentence"
    assert profile_for_item(by_id["sentence:s-tom-singt:tts"]) == "sentence"

    # Aufgabenansagen bleiben Prompts, auch wenn sie auf einen Punkt enden.
    for text in (
        "Baue das Wort Mama.",
        "Ordne das Wort - Mama - dem Bild zu.",
        "Ordne das richtige Bild zu.",
        "Zeichne den Buchstaben - M - nach und sammle dabei alle Sterne.",
        "Schiebe m und a zusammen. Welche Silbe entsteht.",
    ):
        assert not reads_as_bare_sentence(text), text


def test_no_text_is_rendered_under_two_profiles_by_accident():
    """Ein Text, zwei Profile heißt: doppelt rendern, doppelt kuratieren, einer fliegt raus.

    Erlaubt bleibt genau eine Paarung: der Laut `Ei` und das Wort „Ei" klingen
    gleich, ein Clip trägt beide. `monster` ist eine gewollte *Variante* desselben
    Textes (der Fresser spricht das Lemma in eigener Aufnahme) und landet im
    Index unter `variants.monster` — es zählt hier nicht als Kollision.
    """
    from collections import defaultdict

    from ttskit.extract import profile_for_item, sound_pair_graphemes
    from ttskit.paths import Paths

    profiles_by_text = defaultdict(set)
    graphemes = sound_pair_graphemes(Paths().sound_pairs_kt)
    for item in extract_items(CONTENT_DIR, monster_graphemes=graphemes):
        profiles_by_text[item.text].add(profile_for_item(item))
    collisions = {t: sorted(p - {"monster"}) for t, p in profiles_by_text.items()
                  if len(p - {"monster"}) > 1}
    assert collisions == {"Ei": ["phoneme", "word"]}, collisions


def test_a_question_is_never_a_bare_sentence():
    """Die einzigen Fragen der Fibel sind Rechenaufgaben, und die werden nicht
    als Ganzes extrahiert. Alles andere mit „?" ist ein Autorenfehler — der darf
    nicht zusätzlich die erzählende Satz-Melodie bekommen."""
    assert not reads_as_bare_sentence("Hörst du das M?")
    assert reads_as_bare_sentence("Tom singt.")
    assert reads_as_bare_sentence("Mama Maus!")


def test_extra_strings_include_feeder_strings(content_dir):
    from ttskit.paths import Paths
    import json

    extra = json.loads(Paths().extra_strings.read_text())
    by_id = {i.id: i for i in extract_items(content_dir, extra_strings=extra)}
    assert by_id["ui:feederPrompt"].text == "Füttere die Laut-Fresser."
    assert profile_for_item(by_id["ui:feederPrompt"]) == "prompt"
    assert by_id["ui:feederYuck"].text == "Bäh!"
    assert by_id["ui:feederContent"].text == "Mmmmh!"
    for key in ("ui:feederYuck", "ui:feederContent"):
        assert by_id[key].field == "monsterTts"
        assert profile_for_item(by_id[key]) == "monster"


def test_monster_profile_exists_and_is_exportable():
    import json
    from ttskit.paths import Paths
    from ttskit.export import VARIANT_PROFILES

    profiles = json.loads(Paths().profiles.read_text())["profiles"]
    assert "monster" in profiles
    assert profiles["monster"]["language"] == "german"
    # monster ist eine Variante (siehe VARIANT_PROFILES) und steht deshalb
    # nicht in PROFILE_PRIORITY — es erreicht _collision_winner nie.
    assert "monster" in VARIANT_PROFILES


def test_word_block_speech_mirrors_the_kotlin_rule():
    from ttskit.extract import word_block_speech
    letter_ae = {"id": "letter-ae", "lemma": "Ä", "display": "Ä"}
    # Die Aufschrift zeigt das Atom → das Lemma wird gesprochen, kein eigener Clip.
    assert word_block_speech(letter_ae, "Ä") is None
    assert word_block_speech(letter_ae, "ä") is None
    # Die Aufschrift ist ein anderes Stück → genau sie wird gesprochen.
    assert word_block_speech(letter_ae, "är") == "är"
    # Ohne Atom oder ohne Lemma spricht die App die Aufschrift.
    assert word_block_speech(None, "Ha") == "Ha"
    assert word_block_speech({"id": "x", "lemma": "", "display": "x"}, "Ha") == "Ha"
    assert word_block_speech(letter_ae, " ") is None


def test_word_blocks_that_speak_their_label_get_a_phoneme_clip():
    items = extract_items(CONTENT_DIR)
    blocks = [i for i in items if i.field == "blockTts"]
    texts = {i.text for i in blocks}
    # „Bär" = B + „är": die App spricht „är", also muss es im TTS-UI stehen.
    assert "är" in texts
    assert all(profile_for_item(i) == "phoneme" for i in blocks)
    # Ein Baustein, der sein Atom zeigt („B" in „Bär"), bekommt keinen eigenen Clip.
    assert "B" not in texts
