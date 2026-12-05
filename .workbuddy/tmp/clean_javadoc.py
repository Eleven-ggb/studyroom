#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把 Javadoc 里的 HTML 标签清洗成纯文本。

只处理注释区域（// 与 /* */），字符串 / 字符 / 文本块原样保留。
"""
import os
import re
import sys
from collections import Counter

# 只清这些"真正的 HTML 标签"。故意不含 T / String / token / img 等，
# 它们在注释里是泛型、占位符或被讨论的代码片段，删掉会失真。
INLINE_TAGS = [
    'p', 'b', 'i', 'strong', 'em', 'pre', 'code', 'br', 'hr', 'blockquote',
    'ol', 'ul', 'li', 'table', 'thead', 'tbody', 'tr', 'td', 'th',
    'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'div', 'span', 'sup', 'sub', 'dl', 'dt', 'dd',
]

# 长标签先处理，避免 <b> 吃掉 <blockquote> 之类的前缀
_SORTED_TAGS = sorted(INLINE_TAGS, key=len, reverse=True)

CLOSE_RE = [re.compile(r'</%s\s*>' % t, re.I) for t in _SORTED_TAGS]
OPEN_RE = [re.compile(r'<%s(\s[^<>]*)?/?>' % t, re.I) for t in _SORTED_TAGS]

STATS = Counter()


def strip_tags(s: str) -> str:
    """去掉白名单内的 HTML 标签，保留包裹文本。"""
    for rx in CLOSE_RE:
        s = rx.sub('', s)
    for rx in OPEN_RE:
        s = rx.sub('', s)
    return s


def find_matching_brace(text: str, start: int) -> int:
    """从 text[start] == '{' 开始，返回配对 '}' 的下标；失败返回 -1。"""
    depth = 0
    for j in range(start, len(text)):
        ch = text[j]
        if ch == '{':
            depth += 1
        elif ch == '}':
            depth -= 1
            if depth == 0:
                return j
    return -1


INLINE_RX = re.compile(r'\{(?:@code|@link)\b')


def unwrap_inline(text: str) -> str:
    """{@code xxx} -> xxx，{@link xxx} -> xxx（去 { 保留内容，支持跨行与嵌套大括号）。"""
    out = []
    i = 0
    while True:
        m = INLINE_RX.search(text, i)
        if not m:
            out.append(text[i:])
            break
        out.append(text[i:m.start()])
        end = find_matching_brace(text, m.start())
        if end < 0:
            # 括号不配对：原样保留，避免吞掉后文
            out.append(text[m.start():])
            break
        whole = text[m.start():end + 1]
        inner = text[m.start() + len(m.group(0)):end]
        if inner.startswith(' '):
            inner = inner[1:]
        if m.group(0) == '{@link':
            inner = inner.strip()
            if inner.startswith('#'):
                inner = inner[1:]
            STATS['link'] += 1
        else:
            STATS['code'] += 1
        out.append(inner)
        i = end + 1
    return ''.join(out)


def convert_table_row(content: str):
    """<tr><th>a</th><td>b</td></tr> -> ("a | b", True/False 是否表头行)。"""
    if not re.match(r'^<tr\b', content, re.I):
        return None
    cells = re.findall(r'<t([hd])\b[^<>]*>(.*?)</t\1>', content, re.I | re.S)
    if not cells:
        return None
    is_header = any(kind.lower() == 'h' for kind, _ in cells)
    vals = [strip_tags(v).strip() for _, v in cells]
    return ' | '.join(vals), is_header


def split_star(line: str):
    """拆出 (前缀, 正文)。前缀含缩进与 '*'，正文是 '* ' 之后的部分。"""
    m = re.match(r'^(\s*\*)( ?)(.*)$', line)
    if not m:
        return None
    return m.group(1), m.group(3)


def reindent_li_continuations(lines):
    """
    <li> 被替换成 "- " 后，原本对齐在 <li> 文字下的续行会多出 4 格。
    这里把续行整体左移，让它们重新对齐到 "- " 之后。
    """
    out = []
    shift = 0
    for line in lines:
        sp = split_star(line)
        if sp is None:
            out.append(line)
            continue
        star, content = sp
        stripped = content.lstrip()
        lead = len(content) - len(stripped)

        if re.match(r'^<li>', stripped, re.I):
            shift = lead + 2
            out.append(line)
            if '</li>' in stripped:
                shift = 0
            continue

        if shift and stripped:
            new_lead = lead - shift if lead >= shift else 0
            out.append(star + ' ' + ' ' * new_lead + stripped)
            STATS['li_cont_reindent'] += 1
            if '</li>' in stripped:
                shift = 0
            continue

        if shift and not stripped:
            shift = 0
        out.append(line)
    return out


def process_body_line(line: str):
    """处理注释体的一行，返回 (若干输出行, 是否删除该行)。"""
    sp = split_star(line)
    if sp is None:
        return [line], False
    star, content = sp
    content = content.rstrip()
    stripped = content.lstrip()

    # <ol> / <ul> / <table ...> 独占一行 -> 整行删除
    if re.fullmatch(r'<(ol|ul|table)(\s[^<>]*)?>', stripped, re.I):
        STATS['block_open_dropped'] += 1
        return [], True

    # </ol> / </ul> / </table> 独占一行 -> 变成空注释行（段落分隔）
    if re.fullmatch(r'</(ol|ul|table)>', stripped, re.I):
        STATS['block_close_blank'] += 1
        return [star], False

    # <li> 在行首 -> "- "，丢掉原来的缩进
    m = re.match(r'^<li>(.*)$', stripped, re.I)
    if m:
        STATS['li'] += 1
        rest = strip_tags(m.group(1)).rstrip()
        return [star + ' - ' + rest if rest else star + ' -'], False

    # 表格行 -> 管道分隔
    row = convert_table_row(stripped)
    if row is not None:
        cells, is_header = row
        STATS['tr'] += 1
        out = [star + ' ' + cells]
        if is_header:
            out.append(star + ' ' + ' | '.join(['---'] * (cells.count(' | ') + 1)))
            STATS['th_sep'] += 1
        return out, False

    content = strip_tags(content).rstrip()
    return [star + (' ' + content if content else '')], False


def process_block(block: str) -> str:
    """处理 /* ... */ 或 /** ... */ 整块。"""
    lines = block.split('\n')

    if len(lines) == 1:
        # 单行块注释：/** xxx */ 或 /* xxx */
        m = re.match(r'^(\s*/\*\*?)(.*?)(\*/)\s*$', block, re.S)
        if not m:
            return block
        head, content, tail = m.groups()
        new = strip_tags(unwrap_inline(content))
        new = new.replace('&lt;', '<').replace('&gt;', '>')
        if new != content:
            STATS['single_line_block'] += 1
        return head + new + tail

    head, tail, body = lines[0], lines[-1], lines[1:-1]

    # 头部若带正文（/** 文案），一并清洗
    if head.strip() != '/**' and head.strip() != '/*':
        m = re.match(r'^(\s*/\*\*?)(.*)$', head)
        if m:
            head = m.group(1) + strip_tags(unwrap_inline(m.group(2)))
            STATS['head_inline'] += 1

    # 尾部若带正文（... */），一并清洗
    if tail.strip() != '*/':
        m = re.match(r'^(\s*\*)(.*?)(\*/\s*)$', tail, re.S)
        if m:
            tail = m.group(1) + strip_tags(unwrap_inline(m.group(2))) + m.group(3)
            STATS['tail_inline'] += 1

    joined = '\n'.join(body)
    joined = unwrap_inline(joined)

    out = []
    for line in reindent_li_continuations(joined.split('\n')):
        produced, _ = process_body_line(line)
        out.extend(produced)

    # 空白行归一：去首尾空行 + 连续空行合并为一行
    def is_blank(l):
        sp = split_star(l)
        return sp is not None and sp[1].strip() == ''

    while out and is_blank(out[0]):
        out.pop(0)
        STATS['trim_blank'] += 1
    while out and is_blank(out[-1]):
        out.pop()
        STATS['trim_blank'] += 1

    merged = []
    for l in out:
        if is_blank(l) and merged and is_blank(merged[-1]):
            STATS['collapse_blank'] += 1
            continue
        merged.append(l)

    result = '\n'.join([head] + merged + [tail])
    result = result.replace('&lt;', '<').replace('&gt;', '>')
    return result


def process_line_comment(text: str) -> str:
    new = strip_tags(unwrap_inline(text))
    new = new.replace('&lt;', '<').replace('&gt;', '>')
    if new != text:
        STATS['line_comment'] += 1
    return new


def transform(src: str) -> str:
    """按 Java 词法切分，只改注释段。"""
    out = []
    i, n = 0, len(src)
    while i < n:
        # 文本块
        if src.startswith('"""', i):
            j = i + 3
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src.startswith('"""', j):
                    j += 3
                    break
                j += 1
            out.append(src[i:j])
            i = j
            continue
        c = src[i]
        # 普通字符串
        if c == '"':
            j = i + 1
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src[j] == '"':
                    j += 1
                    break
                if src[j] == '\n':
                    break
                j += 1
            out.append(src[i:j])
            i = j
            continue
        # 字符字面量
        if c == "'":
            j = i + 1
            while j < n:
                if src[j] == '\\':
                    j += 2
                    continue
                if src[j] == "'":
                    j += 1
                    break
                if src[j] == '\n':
                    break
                j += 1
            out.append(src[i:j])
            i = j
            continue
        # 行注释
        if src.startswith('//', i):
            j = src.find('\n', i)
            j = n if j < 0 else j
            out.append(process_line_comment(src[i:j]))
            i = j
            continue
        # 块注释
        if src.startswith('/*', i):
            j = src.find('*/', i + 2)
            j = n if j < 0 else j + 2
            out.append(process_block(src[i:j]))
            i = j
            continue
        out.append(c)
        i += 1
    return ''.join(out)


def main():
    dry = '--dry' in sys.argv
    root = sys.argv[1] if len(sys.argv) > 1 and not sys.argv[1].startswith('--') else '.'
    files = []
    for dirpath, _, names in os.walk(root):
        for name in names:
            if name.endswith('.java'):
                files.append(os.path.join(dirpath, name))
    files.sort()

    changed = []
    for path in files:
        with open(path, encoding='utf-8') as f:
            src = f.read()
        new = transform(src)
        if new != src:
            changed.append(path)
            if not dry:
                with open(path, 'w', encoding='utf-8', newline='') as f:
                    f.write(new)

    print('扫描文件: %d, 有改动: %d, 模式: %s' % (len(files), len(changed), 'dry-run' if dry else '已写入'))
    for k, v in sorted(STATS.items()):
        print('  %-20s %d' % (k, v))
    if dry:
        print('\n改动文件前 12 个:')
        for p in changed[:12]:
            print('  ' + p)


if __name__ == '__main__':
    main()
