#!/usr/bin/env python3
"""Convert the pinned Hex book authoring format after JSON5 normalization."""
import argparse
import hashlib
import json
import re
from pathlib import Path

BOOK = "hexcasting:thehexbook"
ROOT = Path("data/hexcasting/modonomicon/books/thehexbook")
SOURCE = Path("assets/hexcasting/patchouli_books/thehexbook")
HEX_PAGES = {"pattern", "manual_pattern", "manual_pattern_nosig", "brainsweep", "crafting_multi"}
TOKEN = re.compile(r"\$\(([^)]*)\)|/\$")
STACK = re.compile(r'([a-z0-9_:.\-/]+)(?:\[(.*)\])?')
LINK = {"l", "link", "t", "tooltip", "k", "keybind"}
STYLES = {"b": "**", "o": "*", "italic": "*", "italics": "*", "l": "**", "bold": "**",
          "m": "~~", "strike": "~~", "n": "++", "underline": "++"}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2, sort_keys=True) + "\n", encoding="utf-8")


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def stack(source):
    media_jar = re.fullmatch(r"hexical:media_jar\{BlockEntityTag:\{media:(\d+),id:'hexical:media_jar'\}\}", source)
    if media_jar:
        return {"id": "hexical:media_jar", "components": {"minecraft:custom_data": {"media": int(media_jar[1])}}}
    if ":textures/" in source:
        return {"texture": source}
    match = STACK.fullmatch(source)
    if match is None:
        raise ValueError(f"Unknown item syntax: {source}")
    item, patch = match.groups()
    value = {"id": {"minecraft:chain": "minecraft:iron_chain",
                    "complexhex:impetus/rightclick": "complexhex:hexbox"}.get(item, item)}
    if patch:
        components = {}
        for field in re.split(r",(?=[a-z_]+:)", patch):
            key, raw = field.split("=", 1)
            raw = re.sub(r'([{,])([a-z_]+):', r'\1"\2":', raw)
            if raw.startswith("'") and raw.endswith("'"):
                raw = raw[1:-1]
                raw = re.sub(r'([{,])([a-z_]+):', r'\1"\2":', raw)
            components[key if ":" in key else "minecraft:" + key] = json.loads(raw)
        value["components"] = components
    return value


def condition(advancement=None, flag=None):
    if flag and flag not in {"hexcasting:any_interop", "mediaworks:any_container_interop"} and not re.fullmatch(r"mod:[a-z0-9_]+", flag):
        raise ValueError(f"Unknown guide flag {flag}")
    if flag and flag.startswith("mod:") and not advancement:
        return {"type": "modonomicon:mod_loaded", "mod_id": flag.split(":", 1)[1]}
    if not advancement and not flag:
        return {"type": "modonomicon:none"}
    return {"type": "hexcasting:guide_visibility", "advancement": advancement or "", "flag": flag or ""}


class Guide:
    def __init__(self, args):
        self.args = args
        self.source = args.resources / SOURCE
        self.entries = {}
        self.categories = {}
        self.languages = {}
        self.generated = {}
        self.files = {}
        self.links = set()
        self.pages = []
        self.owner = args.owner
        self.language_owner = args.language_owner or self.owner
        self.book = read(args.descriptor) if args.descriptor else None
        self.macros = self.book["macros"] if self.book else read(args.base_manifest)["macros"]
        self.external = read(args.base_manifest) if args.base_manifest else {}
        self.load_records()

    def load_records(self):
        for path in sorted((self.args.resources / f"assets/{self.language_owner}/lang").glob("*.json")):
            self.languages[path.stem] = read(path)
            self.generated[path.stem] = {}
            self.files[path.relative_to(self.args.resources).as_posix()] = sha(path)
        for path in sorted(self.source.rglob("*.json")):
            rel = path.relative_to(self.source)
            self.files[str(SOURCE / rel)] = sha(path)
            if len(rel.parts) < 3:
                continue
            locale, kind, *name = rel.with_suffix("").parts
            if locale != "en_us":
                raise ValueError(f"Localized guide structure requires mapping: {rel}")
            if kind == "templates":
                data = read(path)
                expected = {"pattern", "manual_pattern", "manual_pattern_nosig", "brainsweep", "crafting_multi"}
                if "/".join(name) not in expected:
                    raise ValueError(f"Unmapped guide template: {rel}")
                self.files[str(SOURCE / rel)] = sha(path)
                continue
            records = {"entries": self.entries, "categories": self.categories}[kind]
            records["/".join(name)] = read(path)
        if self.owner == "moreiotas" and self.categories:
            raise ValueError("MoreIotas category ownership must be mapped explicitly")

    @staticmethod
    def target(owner, path, entry):
        category = entry["category"].removeprefix("hexcasting:")
        name = path.removeprefix(category + "/")
        if owner != "hexcasting":
            name = owner + "_" + name
        return f"{category}/{name}"

    def entry_index(self):
        result = dict(self.external.get("entries", {}))
        targets = {row["target"] for row in result.values()}
        for path, entry in self.entries.items():
            source_id = f"{self.owner}:{path}"
            target = self.target(self.owner, path, entry)
            if source_id in result or target in targets:
                raise ValueError(f"Ambiguous guide entry {source_id} at {target}")
            targets.add(target)
            anchors = {}
            for i, page in enumerate(entry["pages"]):
                if isinstance(page, dict) and (anchor := page.get("anchor")):
                    if anchor in anchors:
                        raise ValueError(f"Ambiguous anchor {path}#{anchor}")
                    anchors[anchor] = i
            result[source_id] = {"target": target, "anchors": anchors, "count": len(entry["pages"])}
        return result

    def resolve_link(self, raw, entry):
        if raw.startswith(("https://", "http://")):
            return raw
        path, _, anchor = raw.partition("#")
        path = path or entry
        path = {"casting/influences": "hexcasting:patterns/types"}.get(path, path)
        candidates = [row for key, row in self.index.items()
                      if key == path or key.split(":", 1)[1] == path]
        if len(candidates) > 1 and anchor and not anchor.isdecimal():
            candidates = [row for row in candidates if anchor in row["anchors"]]
        if len(candidates) > 1:
            raise ValueError(f"Ambiguous legacy guide link {raw} in {entry}")
        category = path.removeprefix("hexcasting:")
        if candidates:
            target = candidates[0]
            url = "entry://" + BOOK + "/" + target["target"]
            if anchor:
                if anchor in target["anchors"]:
                    url += "@" + anchor
                elif anchor.isdecimal() and int(anchor) < target["count"]:
                    url += "#" + anchor
                else:
                    raise ValueError(f"Unknown anchor {raw}")
        elif category in self.categories or category in self.external.get("categories", []):
            if anchor:
                raise ValueError(f"Category link has anchor: {raw}")
            url = "category://" + BOOK + "/" + category
        else:
            raise ValueError(f"Unknown guide link {raw}")
        self.links.add((entry, raw, url))
        return url

    def markdown(self, source, entry):
        for macro in sorted(self.macros, key=len, reverse=True):
            source = source.replace(macro, self.macros[macro])
        out, close = [], []
        link_position = link_close = None
        index = 0
        for match in TOKEN.finditer(source):
            out.append(self.escape(source[index:match.start()]))
            index = match.end()
            token = match[1]
            if token in {None, ""}:
                out.extend(reversed(close))
                close.clear()
                link_position = link_close = None
            elif token in {"/l", "/link"}:
                if link_close is not None:
                    out.extend(reversed(close[link_close:]))
                    del close[link_close:]
                    link_position = link_close = None
            elif token in {"br", "br2", "2br", "p", "li"}:
                out.append({"br": "\\\n", "li": "\n- "}.get(token, "\n\n"))
            elif token in STYLES:
                style = STYLES[token]
                out.append(style)
                close.append(style)
            elif token in {"k", "obfuscated", "obf"}:
                out.append("§k")
                close.append("§r")
            elif token == "item" or re.fullmatch(r"#[0-9a-fA-F]{6}", token):
                color = "5555ff" if token == "item" else token[1:]
                marker = f"[#]({color})"
                if link_position is None:
                    out.append(marker)
                    close.append("[#]()")
                else:
                    # CommonMark does not allow a color link nested inside a navigation link.
                    out[link_position] = out[link_position][:-1] + marker + "["
                    close.insert(link_close, "[#]()")
                    link_close += 1
            elif ":" in token and token.split(":", 1)[0] in LINK:
                method, value = token.split(":", 1)
                if method in {"l", "link"}:
                    if link_position is not None:
                        # Patchouli replaces its active click target when an author starts another link.
                        out.extend(reversed(close))
                        close.clear()
                        link_position = link_close = None
                    # This translation references a hopper guide entry absent from the source and target books.
                    if self.owner == "hexical" and entry == "items/media_jar" and value == "patterns/spells/hopper":
                        continue
                    link_position, link_close = len(out), len(close)
                    out.append("[")
                    close.append("](" + self.resolve_link(value, entry) + ")")
                elif method in {"t", "tooltip"}:
                    out.append("[")
                    close.append("](hover:" + self.escape(value) + ")")
                else:
                    if not re.fullmatch(r"[a-z_.]+", value):
                        raise ValueError(f"Unknown key mapping syntax {value!r}")
                    out.append(f"⟦key:{value}⟧")
            else:
                raise ValueError(f"Unmapped Patchouli token {token!r}")
        out.append(self.escape(source[index:]))
        out.extend(reversed(close))
        return "".join(out)

    @staticmethod
    def escape(text):
        return re.sub(r"([\\\x60*_\[\]<>~])", r"\\\1", text)

    def text(self, entry, index, field, source, external=None):
        if not source and external is None:
            return ""
        new_key = f"guide.{self.owner}.{entry.replace('/', '.')}.{index}.{field}"
        english = self.languages["en_us"]
        for locale, language in self.languages.items():
            if locale == "en_us" or source in language or (external and external[0] in language):
                raw = language.get(source, english.get(source, source))
                try:
                    value = self.markdown(raw, entry)
                except ValueError as exc:
                    raise ValueError(f"{locale} {entry} page {index} {field} ({source}): {exc}") from exc
                if external:
                    label, url = external
                    value += "\n\n[" + self.escape(language.get(label, english.get(label, label))) + "](" + url + ")"
                self.generated[locale][new_key] = value
        return new_key

    def page(self, entry, index, original):
        page = {"type": "patchouli:text", "text": original} if isinstance(original, str) else original
        owner, _, kind = page["type"].rpartition(":")
        owner = owner or "patchouli"
        if owner not in {"hexcasting", "patchouli", "hexgloop"}:
            raise ValueError(f"Unclassified page: {entry} {index} {page['type']}")
        result = {"id": page.get("anchor", f"page_{index}")}
        if owner == "hexgloop" and kind == "gloopcipe":
            result.update(type="hexgloop:gloopcipe", recipe=page["recipe"],
                          text=self.text(entry, index, "text", page.get("text", "")))
        elif owner == "hexcasting" and kind in HEX_PAGES:
            result["type"] = "hexcasting:" + kind
            result["text"] = self.text(entry, index, "text", page.get("text", ""))
            for key in ("op_id", "patterns", "hex_size", "recipe", "recipes", "stroke_order"):
                if key in page:
                    result[key] = page[key]
            for key in ("header", "input", "output", "heading"):
                if key in page:
                    result["title" if key in {"header", "heading"} else key] = self.text(entry, index, key, page[key])
        elif self.owner == "hexical" and owner == "hexcasting" and kind == "transmuting":
            result.update(type="hexical:transmuting", recipe=page["recipe"],
                          title=self.text(entry, index, "title", page["title"]),
                          text=self.text(entry, index, "text", page["text"]))
        elif owner == "patchouli" and kind in {"text", "link", "image", "spotlight", "empty", "crafting", "smelting", "entity", "multiblock"}:
            result["type"] = "modonomicon:" + ({"link": "text", "crafting": "crafting_recipe",
                                                "smelting": "smelting_recipe"}.get(kind, kind))
            if kind != "empty":
                external = (page["link_text"], page["url"]) if kind == "link" else None
                result["text"] = self.text(entry, index, "text", page.get("text", ""), external)
                title = self.text(entry, index, "title", page.get("title", ""))
                result["title1" if kind in {"crafting", "smelting"} else "title"] = title
            converted_text = result.get("text")
            if converted_text and any("⟦key:" in values.get(converted_text, "") for values in self.generated.values()):
                if kind not in {"text", "link"}:
                    raise ValueError(f"Key binding on unmapped {kind} page {entry} {index}")
                result["type"] = "hexcasting:formatted_text"
            if kind in {"crafting", "smelting"}:
                result["recipe_id_1"] = page["recipe"]
                if "recipe2" in page:
                    result["recipe_id_2"] = page["recipe2"]
                if "hexcasting:pride_colorizer_pansexual" in (page["recipe"], page.get("recipe2")):
                    result["type"] = "hexcasting:conditional_crafting"
            if kind == "image":
                result.update(images=page["images"], border=page.get("border", False))
            if kind == "spotlight":
                items = re.split(r",(?=[a-z0-9_]+:[a-z0-9_/]+(?:\[|,|$))", page["item"])
                if len(items) == 1:
                    result["item"] = stack(items[0])
                else:
                    result.update(type="hexcasting:spotlight_cycle", items=[stack(item) for item in items])
            if kind == "entity":
                result["entity_id"] = page["entity"]
            if kind == "multiblock":
                result["multiblock_id"] = page["multiblock_id"]
                result["multiblock_name"] = page["name"]
                result.pop("title", None)
        else:
            raise ValueError(f"Unclassified page: {entry} {index} {page['type']}")
        return result

    def run(self):
        self.index = self.entry_index()
        output = self.args.output
        if self.book:
            macros = self.source / "macros.json"
            if macros.exists() and not self.macros.items() <= read(macros).items():
                raise ValueError("Descriptor macros disagree with native runtime overlay")
            write(output / ROOT / "book.json",
                  {"name": self.book["name"],
                   "description": self.text("book", 0, "description", self.book["landing_text"]),
                   "display_mode": "index", "generate_book_item": False,
                   "custom_book_item": "hexcasting:guidebook", "default_auto_scale": True,
                   "locked_category_display": "hidden"})
            self.files["data/hexcasting/patchouli_books/thehexbook/book.json"] = sha(self.args.descriptor)
        for path, source in self.categories.items():
            result = {"name": source["name"],
                      "description": self.text(path, 0, "category_description", source["description"]),
                      "icon": stack(source["icon"]),
                      "sort_number": source.get("sortnum", 0), "display_mode": "index",
                      "condition": condition(flag=source.get("flag"))}
            write(output / ROOT / f"categories/{path}.json", result)
            if "parent" in source:
                parent = source["parent"].removeprefix("hexcasting:")
                if parent not in self.categories and parent not in self.external.get("categories", []):
                    raise ValueError(f"Unknown category parent {source['parent']} for {path}")
                target = f"{parent}/category_{path.rsplit('/', 1)[-1]}"
                if target in {row["target"] for row in self.index.values()}:
                    raise ValueError(f"Category navigation conflicts with entry {target}")
                write(output / ROOT / f"entries/{target}.json",
                      {"type": "modonomicon:category_link", "id": f"hexcasting:{target}",
                       "name": source["name"], "icon": result["icon"], "category": source["parent"],
                       "category_to_open": f"hexcasting:{path}", "sort_number": source.get("sortnum", 0),
                       "x": 0, "y": 0, "condition": result["condition"]})
        for path, source in self.entries.items():
            category = source["category"].removeprefix("hexcasting:")
            if category not in self.categories and category not in self.external.get("categories", []):
                raise ValueError(f"Unresolved category {category} for {path}")
            target = self.index[f"{self.owner}:{path}"]["target"]
            pages = [self.page(path, i, page) for i, page in enumerate(source["pages"])]
            rule = condition(source.get("advancement"), source.get("flag"))
            if rule["type"] != "modonomicon:none":
                for page in pages:
                    page["condition"] = rule
            sort_number = source.get("sortnum", 0)
            if source.get("priority"):
                sort_number -= 10000
            for item, page_number in source.get("extra_recipe_mappings", {}).items():
                if not 0 <= page_number < len(pages):
                    raise ValueError(f"Unknown recipe mapping page in {path}: {page_number}")
                pages[page_number].setdefault("associated_items", []).append(stack(item))
            result = {"type": "modonomicon:content", "id": "hexcasting:" + target,
                      "name": source["name"], "icon": stack(source["icon"]), "category": source["category"],
                      "sort_number": sort_number, "x": 0, "y": 0,
                      "condition": rule,
                      "hide_while_locked": bool(source.get("secret") or source.get("flag")), "pages": pages}
            flag = source.get("flag") or ""
            if flag.startswith("mod:"):
                result["load_condition"] = {"type": "modonomicon:mod_loaded", "mod_id": flag.split(":", 1)[1]}
            write(output / ROOT / f"entries/{target}.json", result)
            self.pages.extend(dict(book=BOOK, locale="en_us", owner=self.owner, entry=path, target=target, category=category,
                                   order=i, id=page["id"], type=page["type"], pattern=page.get("op_id"),
                                   sort_number=source.get("sortnum", 0), output_sort_number=sort_number)
                              for i, page in enumerate(pages))
        for locale, translations in self.generated.items():
            if translations:
                write(output / f"assets/{self.language_owner}/lang/{locale}.json", self.languages[locale] | translations)
        entry_properties = {path: {key: value for key, value in entry.items() if key != "pages"}
                            for path, entry in self.entries.items()}
        write(self.args.manifest, {"owner": self.owner, "entry_properties": entry_properties, "book": BOOK, "macros": self.macros,
                                  "categories": sorted(self.categories), "entries": self.index,
                                  "pages": self.pages, "links": sorted(self.links), "inputs": self.files,
                                  "tool_sha256": sha(Path(__file__)),
                                  "outputs": {path.relative_to(output).as_posix(): sha(path)
                                              for path in sorted(output.rglob("*")) if path.is_file()}})



def namespace(value):
    if not re.fullmatch(r"[a-z0-9_.-]+", value):
        raise argparse.ArgumentTypeError("Expected a Minecraft namespace")
    return value


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("owner", type=namespace)
    parser.add_argument("--language-owner", type=namespace)
    parser.add_argument("resources", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("manifest", type=Path)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--descriptor", type=Path)
    source.add_argument("--base-manifest", type=Path)
    Guide(parser.parse_args()).run()


if __name__ == "__main__":
    main()
