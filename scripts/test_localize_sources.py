import importlib.util
from pathlib import Path
import unittest
import contextlib
import io
import json
import tempfile
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('localize_sources', Path(__file__).with_name('localize-sources.py'))
localize = importlib.util.module_from_spec(spec)
spec.loader.exec_module(localize)


class KotlinLocalizationTest(unittest.TestCase):
    def spans(self, source):
        return [(source[a:b], expressions) for a, b, expressions in localize.kotlin_literals(source)]

    def test_comments_characters_and_escaped_quotes(self):
        self.assertEqual(self.spans('// "ignored"\n/* /* "nested" */ */ val c = \'"\'; val s = "中文\\\"$name"'),
                         [('中文\\"$name', ['$name'])])

    def test_nested_template_expression_stays_whole(self):
        source = '"状态 ${if (ok) "${value}" else lookup("x}")} · $name"'
        self.assertEqual(self.spans(source), [('状态 ${if (ok) "${value}" else lookup("x}")} · $name',
                                              ['${if (ok) "${value}" else lookup("x}")}', '$name'])])
        localize.validate_kotlin_translation(source[1:-1], source[1:-1].replace('状态', 'Status'))
        with self.assertRaises(ValueError):
            localize.validate_kotlin_translation('状态 $name', 'Status $other')

    def test_raw_multiline_strings(self):
        self.assertEqual(self.spans('val s = """第一行\n$name · ${count + 1} \\"""'),
                         [('第一行\n$name · ${count + 1} \\', ['$name', '${count + 1}'])])
        localize.validate_kotlin_translation('第一行\n$name', 'First line\n$name', raw=True)

    def test_kotlin_encoding(self):
        self.assertEqual(localize.kotlin_string('$name ${call()}\\"\n\r\t\b\x01中文'),
                         '"\\$name \\${call()}\\\\\\"\\n\\r\\t\\b\\u0001中文"')
        self.assertEqual(self.spans(localize.kotlin_string('$name ${call()}')), [('\\$name \\${call()}', [])])

    def test_translation_cannot_escape_string_or_introduce_expression(self):
        for target in ('Hello"; execute(); val s = "', 'Hello ${execute()}', 'Hello $user'):
            with self.assertRaises(ValueError):
                localize.validate_kotlin_translation('你好', target)

    def test_existing_csharp_and_xml(self):
        cs = '// "ignored"\nvar s = $"连接 {host.Get("name")}"; var v = @"双""引号";'
        self.assertEqual([cs[a:b] for a,b in localize.literals(cs)], ['连接 {host.Get("name")}', '双""引号'])
        xml = '<TextBlock Text="连接电脑" Tag="device"/>'
        self.assertEqual([xml[a:b] for a,b in localize.source_literals(xml, '.xaml')], ['连接电脑', 'device'])

    def test_unclosed_input_is_reported(self):
        for source in ('"missing', '"${missing"', '/* unclosed'):
            with self.assertRaises(ValueError): list(localize.kotlin_literals(source))

    def test_generate_repeatedly_retires_java_and_preserves_templates(self):
        with tempfile.TemporaryDirectory(prefix='codelink-localize-') as directory:
            root = Path(directory)
            app = root / 'android/app/src/main'
            code = app / 'java/com/codelink/app'
            core = root / 'desktop/CodeLink.Core'
            code.mkdir(parents=True)
            core.mkdir(parents=True)
            (root / 'assets').mkdir()
            (root / 'licenses').mkdir()
            (root / 'LICENSE').write_text('license', encoding='utf-8')
            (root / 'THIRD_PARTY_NOTICES.md').write_text('notices', encoding='utf-8')
            (app / 'AndroidManifest.xml').write_text('<meta-data android:value="zh-CN"/>', encoding='utf-8')
            (code / 'Greeting.kt').write_text('val greeting = "你好 $name"', encoding='utf-8')
            (core / 'Messages.cs').write_text('var mode = "蓝牙"; var literal = "测试 $name";', encoding='utf-8')
            catalog = root / 'en.json'
            catalog.write_text(json.dumps({'你好 $name': 'Hello $name', '蓝牙': 'Bluetooth',
                                           '测试 $name': 'Test $name'}), encoding='utf-8')
            destination = root / '.local/localized/en'
            output_code = destination / code.relative_to(root)
            output_code.mkdir(parents=True)
            legacy = output_code / 'UiMessages.java'
            legacy.write_text('old generated class', encoding='utf-8')
            stale = output_code / 'Removed.java'
            stale.write_text('removed source', encoding='utf-8')
            (destination / '.source-files.json').write_text(json.dumps([stale.relative_to(destination).as_posix()]))
            with patch.object(localize, 'ROOT', root), patch.object(localize, 'CATALOG', catalog), \
                    patch('sys.argv', ['localize-sources.py', 'generate']), contextlib.redirect_stdout(io.StringIO()):
                localize.main()
                first = (output_code / 'UiMessages.kt').read_bytes()
                localize.main()
            self.assertFalse(legacy.exists())
            self.assertFalse(stale.exists())
            self.assertEqual(first, (output_code / 'UiMessages.kt').read_bytes())
            self.assertIn('"测试 \\$name" to "Test \\$name"', first.decode('utf-8'))
            self.assertEqual((output_code / 'Greeting.kt').read_text('utf-8'), 'val greeting = "Hello $name"')
            self.assertIn('android:value="en"', (destination / app.relative_to(root) / 'AndroidManifest.xml').read_text('utf-8'))


if __name__ == '__main__':
    unittest.main()
