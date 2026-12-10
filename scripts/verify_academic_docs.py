"""Check academic links, real source excerpts, passed test evidence and UML names.

Run after scripts/Test-JavaCore.ps1. This checks source text, never generates Java
or uses reflection. It does not claim Mermaid visual rendering or teacher sign-off.
"""
from pathlib import Path
import argparse
import hashlib
import json
import re
import struct
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / 'backend-java'
ACADEMIC = ROOT / 'documentation/academic'
SOURCE = BACKEND / 'src/main/java/bd/edu/diu/stockpilot'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--static-only', action='store_true',
                        help='Check documentation and original evidence without claiming full integration success')
    options = parser.parse_args()
    sources = {file.stem: file for file in SOURCE.rglob('*.java')}
    assert sources, 'No actual Java source found'
    markdown = list(ROOT.glob('*.md')) + list((ROOT / 'documentation').rglob('*.md')) + [BACKEND / 'README.md']
    link_count = 0
    for file in markdown:
        body = file.read_text(encoding='utf-8')
        assert body.count('```') % 2 == 0, f'Unclosed code fence: {file}'
        assert not re.search(r'[ \t]+$', body, re.M), f'Trailing whitespace: {file}'
        assert '\ufffd' not in body, f'Encoding replacement character: {file}'
        for target in re.findall(r'\[[^\]]+\]\(([^)]+)\)', body):
            if re.match(r'https?://|#', target):
                continue
            target = target.split('#')[0].strip('<>')
            assert (file.parent / target).exists(), f'Broken link: {file}: {target}'
            link_count += 1

    suites = [ET.parse(file).getroot() for file in (BACKEND / 'target/surefire-reports').glob('TEST-*.xml')]
    assert suites, 'Run the Maven Wrapper test suite first'
    tests = sum(int(suite.attrib['tests']) for suite in suites)
    expected_counts = {'BillingAndInvoiceTest': 15, 'DemoExecutionTest': 5,
                       'PortsAndFileTest': 11, 'SalesAndProfitTest': 12,
                       'StorageAndInventoryTest': 23, 'UserAndProductTest': 12,
                       'AccountInfrastructureTest': 7, 'AccountHttpIntegrationTest': 29,
                       'DatabaseInfrastructureTest': 6, 'SessionExpiryAndAbuseTest': 1,
                       'CatalogHttpIntegrationTest': 47, 'CatalogPersistenceTest': 6,
                       'IntakeHttpIntegrationTest': 35, 'IntakePersistenceTest': 8, 'BillingMonitoringTest': 8, 'WithdrawalSalesTest': 9}
    actual_counts = {suite.attrib['name'].split('.')[-1]: int(suite.attrib['tests']) for suite in suites}
    all_required_executed = all(actual_counts.get(name) == count for name, count in expected_counts.items())
    newest_source = max(p.stat().st_mtime for p in (BACKEND / "src").rglob("*") if p.is_file())
    reports_fresh = all(p.stat().st_mtime >= newest_source for p in (BACKEND / "target/surefire-reports").glob("TEST-*.xml"))
    full_suite_passed = reports_fresh and all_required_executed and all(
        int(suite.attrib[key]) == 0 for suite in suites for key in ('failures', 'errors', 'skipped'))
    if not options.static_only:
        assert full_suite_passed, 'Required suite is not green; current phase remains incomplete'
    passed = set()
    for suite in suites:
        for case in suite.findall('testcase'):
            if not any(case.find(tag) is not None for tag in ('failure', 'error', 'skipped')):
                passed.add(case.attrib['classname'].split('.')[-1] + '.' + case.attrib['name'])

    mapping = (ACADEMIC / 'OOP_CONCEPT_MAPPING.md').read_text(encoding='utf-8')
    evidence_sections = re.split(r'\n### \d+\. ', mapping)[1:]
    for section in evidence_sections:
        target = re.search(r'\*\*Java source:\*\* \[[^\]]+\]\(([^)]+)\)', section)[1]
        java = (ACADEMIC / target).read_text(encoding='utf-8')
        excerpt = re.search(r'```java\n(.*?)\n```', section, re.S)[1]
        assert excerpt in java, f'Stale source excerpt: {target}'
        test = re.search(r'\*\*Relevant automated test:\*\* \[([^\]]+)\]', section)[1]
        assert test in passed, f'Evidence test was not executed successfully: {test}'
        for field in ('Syllabus reference', 'Status', 'Class', 'Method/member', 'How', 'Why',
                      'Real business purpose', 'Simple viva explanation', 'Expected viva question', 'Answer'):
            assert '**' + field + ':' in section, f'Missing evidence field: {field}'
    assert len(evidence_sections) == 38
    assert len(re.findall(r'^\| [^|]+ \| Official \|', mapping, re.M)) == 25

    uml = (ACADEMIC / 'UML_CLASS_DIAGRAM.md').read_text(encoding='utf-8')
    active = None
    uml_classes = set()
    for raw_line in uml.splitlines():
        line = raw_line.strip()
        definition = re.match(r'class (\w+) \{', line)
        if definition:
            active = definition[1]
            assert active in sources, f'UML class has no source: {active}'
            uml_classes.add(active)
        elif line == '}':
            active = None
        elif active:
            java = sources[active].read_text(encoding='utf-8')
            method = re.match(r'[+\-#~](\w+)\(', line)
            if method:
                assert re.search(r'\b' + method[1] + r'\s*\(', java), f'UML method absent: {active}.{method[1]}'
            elif re.match(r'[+\-#~]', line):
                field = line.split()[-1]
                assert re.search(r'\b' + re.escape(field) + r'\s*(?:=|;)', java), f'UML member absent: {active}.{field}'
    for parent, child in re.findall(r'(\w+) <\|-- (\w+)', uml):
        assert re.search(r'extends\s+' + parent + r'\b', sources[child].read_text()), f'Wrong generalization: {child}/{parent}'
    for interface, implementation in re.findall(r'(\w+) <\|\.\. (\w+)', uml):
        assert re.search(r'implements\s+' + interface + r'\b', sources[implementation].read_text()), f'Wrong realization: {implementation}/{interface}'
    for edge in ('Customer "1" -- "0..*" StorageBatch', 'Warehouse "0..1" o-- "0..*" StorageUnit',
                 'Invoice "1" *-- "0..*" InvoiceItem', 'ProfitAnalysisService ..> PriceForecast'):
        assert edge in uml, f'Missing relationship: {edge}'

    catalog = (ACADEMIC / 'JAVA_CLASS_EXPLANATION.md').read_text(encoding='utf-8')
    assert all(file.relative_to(ROOT).as_posix() in catalog + mapping for file in sources.values()), 'Source inventory/mapping incomplete'
    forbidden = ('org.springframework', 'jakarta.persistence', 'lombok', 'java.lang.reflect', 'java.net.http', 'javax.swing')
    core_sources = [file for file in sources.values() if file.relative_to(SOURCE).parts[0] in
                    ('domain', 'service', 'local', 'util', 'demo')]
    assert len(core_sources) == 74, 'Original core source inventory changed'
    manifest = json.loads((ROOT / 'scripts/phase03-source-sha256.json').read_text(encoding='utf-8'))
    assert len(manifest) == 80, 'Expected all 74 original source and six test files'
    for path, expected in manifest.items():
        assert hashlib.sha256((ROOT / path).read_bytes()).hexdigest() == expected, f'Phase 03 source changed: {path}'
    phase04 = json.loads((ROOT / 'scripts/phase04-source-sha256.json').read_text(encoding='utf-8'))
    original_test_files = {path: value for path, value in phase04.items() if '/src/test/' in path}
    assert len(original_test_files) == 11, 'Expected all original Phase03/04 test/helper files'
    for path, expected in original_test_files.items():
        assert hashlib.sha256((ROOT / path).read_bytes()).hexdigest() == expected, f'Original test changed: {path}'
    phase05 = json.loads((ROOT / 'scripts/phase05-source-sha256.json').read_text(encoding='utf-8'))
    prior_tests = {path: value for path, value in phase05.items() if '/src/test/' in path}
    assert len(prior_tests) == 13, 'Expected all Phase03-05 test/helper sources'
    for path, expected in prior_tests.items():
        assert hashlib.sha256((ROOT / path).read_bytes()).hexdigest() == expected, f'Prior regression changed: {path}'
    for file in core_sources:
        body = file.read_text(encoding='utf-8')
        assert not any(re.search(r'^import\s+' + re.escape(package), body, re.M) for package in forbidden), file
        assert not re.search(r'\.stream\(', body), f'Unexpected stream-heavy core: {file}'
    versions = set()
    for file in (BACKEND / 'target/classes').rglob('*.class'):
        magic, minor, major = struct.unpack('>IHH', file.read_bytes()[:8])
        assert magic == 0xCAFEBABE
        versions.add(major)
    assert versions == {65}, f'Expected Java21 class-file format: {versions}'
    print(json.dumps({'production_demo_java_files': len(sources), 'pure_core_files': len(core_sources),
                      'original_files_unchanged': len(manifest), 'passed_test_cases_in_reports': len(passed),
                      'full_suite_passed': full_suite_passed, 'reports_fresh_for_current_source': reports_fresh, 'mode': 'static-only' if options.static_only else 'full',
                      'required_test_methods': sum(expected_counts.values()),
                      'evidence_records': len(evidence_sections), 'explicit_official_topics': 25,
                      'uml_classes_checked': len(uml_classes), 'markdown_files': len(markdown),
                      'local_links_checked': link_count, 'class_file_major': 65,
                      'runtime_tested': 'installed Java25, not Java21',
                      'framework_imports_in_core': 'none', 'diagram_rendering': 'not performed'}, indent=2))


if __name__ == '__main__':
    main()
