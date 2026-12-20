import json
import pathlib
import subprocess
import sys
import tempfile
import unittest

SCANNER=pathlib.Path(__file__).with_name('native-english-coverage.py')


class NativeCoverageExtraction(unittest.TestCase):
    def run_fixture(self, source, entries):
        with tempfile.TemporaryDirectory() as tmp:
            root=pathlib.Path(tmp)
            app=root/'app/src/main/java/eg/rafeeq/app'
            d=app/'i18n'
            d.mkdir(parents=True)
            (d/'TransitServicesChrome.kt').write_text('object TransitServicesChrome { val en = mapOf('+entries+') }', encoding='utf-8')
            (app/'Example.kt').write_text(source,encoding='utf-8')
            res=subprocess.run([sys.executable,str(SCANNER),'--root',tmp,'--check'],check=False,capture_output=True,text=True)
            return res.returncode,json.loads(res.stdout)

    def test_english_must_cover_the_key_the_actual_call_requests(self):
        src='''
        object Copy { const val TITLE = "الأوراق المطلوبة" }
        /* /* Arabic in comments is not a lookup. */ transit.tr("مش ظاهر") */
        private fun tr(ar: String) = TransitServicesChrome.tr(ar)
        fun example() { Text("${tr("قائمة الأوراق")} (${tr(if (flag) "سجل" else "ابحث")})")
          Text(TransitServicesChrome.tr(Copy.TITLE)) }
        '''
        entries='"قائمة الأوراق" to "Document list", "سجل" to "Register", "ابحث" to "Search", "الأوراق المطلوبة" to "Required documents"'
        rc,out=self.run_fixture(src,entries)
        self.assertEqual(rc,0)
        self.assertEqual(out['summary']['lookupSites'],4)
        self.assertEqual(out['summary']['rawMissing'],0)
        self.assertEqual({r['key'] for r in out['lookups']},{'قائمة الأوراق','سجل','ابحث','الأوراق المطلوبة'})
        rc,out=self.run_fixture(src,entries.replace('"الأوراق المطلوبة" to "Required documents"','"الأوراق المطلوبة" to ""'))
        self.assertEqual(rc,1)
        self.assertEqual(out['summary']['missingLookups'],1)

    def test_raw_display_and_template_arguments_both_guard_release(self):
        rc,out=self.run_fixture('''fun draw() {
          Text("معروض بالعربي")
          Text(TransitServicesChrome.tr("قطار {n}", mapOf("n" to 2)))
          Text(TransitServicesChrome.tr(serverContent))
        }''','"قطار {n}" to "Train"')
        self.assertEqual(rc,1)
        self.assertEqual(out['summary']['rawMissing'],1)
        self.assertEqual(out['summary']['missingLookups'],1)
        self.assertEqual(out['lookups'][0]['reason'],'English value changes the template fields')
        self.assertEqual(out['summary']['dynamicUnresolved'],1)

    def test_template_containing_arabic_ui_is_not_passed_as_translated(self):
        rc,out=self.run_fixture('''fun draw() { Text("المواعيد: ${model.time}") }''','"المواعيد" to "Times"')
        self.assertEqual(rc,2)
        self.assertEqual(out['summary']['rawReview'],1)


if __name__=='__main__':
    unittest.main()
