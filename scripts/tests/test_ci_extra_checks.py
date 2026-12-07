"""Keep account-free tool pins and the JDBC false-positive exception narrow."""
from pathlib import Path
import re
import sys
import tomllib
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts'))
from ci_extra_checks import IMAGES


class ExtraChecksTests(unittest.TestCase):
    def test_container_tools_use_immutable_digests(self):
        for image in IMAGES.values():
            self.assertRegex(image, r'@sha256:[0-9a-f]{64}$')

    def test_jdbc_exception_does_not_ignore_files_or_real_credentials(self):
        config = tomllib.loads((ROOT / '.gitleaks.toml').read_text())
        self.assertTrue(config['extend']['useDefault'])
        self.assertEqual(len(config['allowlists']), 2)
        allowlist = config['allowlists'][0]
        self.assertNotIn('paths', allowlist)
        self.assertNotIn('commits', allowlist)
        regex, = allowlist['regexes']
        self.assertIsNotNone(re.fullmatch(regex, 'keycloak-db:5432/keycloak"'))
        self.assertIsNone(re.fullmatch(regex, 'keycloak-db:my-secret-password"'))

    def test_local_soap_credentials_allowlist_is_commit_and_path_scoped(self):
        config = tomllib.loads((ROOT / '.gitleaks.toml').read_text())
        allowlist = config['allowlists'][1]
        self.assertEqual(
            allowlist['commits'],
            [
                '8bcccf419a4357b59667dad0069069cb32b3521a',
                '2dfe9c86fe6f8c181d40652a067a6f14b35bafe1',
                '49b987370333674b0fc9e2ebcdfb17fe5ab5a141',
                'a5c507e7e9853fe0c0248bbb9765c14795a2eaa8',
            ],
        )
        self.assertEqual(allowlist['condition'], 'AND')
        self.assertEqual(
            allowlist['paths'],
            [
                r'^system-integration/exam/soap/compose\.yaml$',
                r'^system-integration/exam/soap/src/main/resources/application\.properties$',
            ],
        )
        self.assertNotIn('regexes', allowlist)
        self.assertNotIn('stopwords', allowlist)


if __name__ == '__main__':
    unittest.main()
