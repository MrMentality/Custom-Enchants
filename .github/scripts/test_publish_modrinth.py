"""Offline fixtures for safe Modrinth upload from a published GitHub release."""
import copy
import hashlib
import io
import json
import pathlib
import tempfile
import unittest
import zipfile
from unittest.mock import patch
import publish_modrinth as m

ENV={"GITHUB_REPOSITORY":m.REPO,"GITHUB_REF":"refs/heads/main","GITHUB_EVENT_NAME":"workflow_dispatch",
     "GITHUB_ACTOR":m.OWNER,"TRIGGERING_ACTOR":m.OWNER,"OWNER_APPROVED":"true","RELEASE_MC":"1.21.11",
     "RELEASE_VERSION":"3.3.0","EXPECTED_COMMIT":m.PINS_330['1.21.11'][0],"EXPECTED_JAR_SHA256":m.PINS_330['1.21.11'][1]}
P=m.plan(ENV)


class FakeGH:
    def __init__(self):
        self.ref={"ref":"refs/tags/"+P['tag'],"object":{"type":"commit","sha":P['sha']}}
        self.release={"id":7,"tag_name":P['tag'],"draft":False,"prerelease":False,"published_at":"2026-12-30T00:00:00Z","target_commitish":"main","assets":[]}
        for n,i,digest in ((P['jar'],8,P['digest']),("SHA256SUMS",9,"a"*64)):
            self.release['assets'].append({'name':n,'id':i,'size':100,'state':'uploaded','digest':'sha256:'+digest,
                                           'browser_download_url':f"https://github.com/{m.REPO}/releases/download/{P['tag']}/{n}"})
    def get(self,path):
        if path.startswith('/git/ref/tags/'): return self.ref
        if path.startswith('/releases/tags/'): return self.release
        raise AssertionError(path)


class FakeMR:
    def __init__(self):
        self.project={'id':m.PROJECT,'title':m.TITLE,'slug':m.SLUG,'project_type':'mod','status':'approved','source_url':f'https://github.com/{m.REPO}',
                      'license':{'id':'GPL-3.0-only'},'loaders':['fabric'],'game_versions':list(m.MC_TARGETS),'client_side':'required','server_side':'required'}
        self.deps={i:{'id':i,'slug':slug,'project_type':'mod','loaders':['fabric'],'game_versions':list(m.MC_TARGETS)} for i,slug,_ in m.DEPS}
        self.versions=[]
    def get(self,path):
        if path==f'/project/{m.PROJECT}':return self.project
        if path.startswith(f'/project/{m.PROJECT}/version'):return self.versions
        return self.deps[path.rsplit('/',1)[1]]


class GuardTests(unittest.TestCase):
    def test_exact_published_330_identities_and_names(self):
        for mc,version_number,jar in [('1.20.1','3.3.0','custom-enchants-3.3.0.jar'),('1.21.1','3.3.0-mc1.21.1','custom-enchants-3.3.0-mc1.21.1.jar'),('1.21.11','3.3.0-mc1.21.11','custom-enchants-3.3.0-mc1.21.11.jar')]:
            commit,digest=m.PINS_330[mc];p=m.plan(dict(ENV,RELEASE_MC=mc,EXPECTED_COMMIT=commit,EXPECTED_JAR_SHA256=digest))
            self.assertEqual((p['number'],p['jar'],p['tag']), (version_number,jar,'v'+version_number))
    def test_owner_guard_and_pins(self):
        for k,bad in {'GITHUB_REPOSITORY':'fork/repo','GITHUB_REF':'refs/heads/wiki','GITHUB_EVENT_NAME':'push','GITHUB_ACTOR':'other','TRIGGERING_ACTOR':'other','OWNER_APPROVED':'false','RELEASE_MC':'1.21.2','RELEASE_VERSION':'3.3;exit','EXPECTED_COMMIT':'a'*40,'EXPECTED_JAR_SHA256':'b'*64}.items():
            with self.subTest(k=k),self.assertRaises(m.Refused):m.plan(dict(ENV,**{k:bad}))
    def test_published_release_tag_and_assets(self):
        f=FakeGH(); rid,assets=m.published_assets(f,P);self.assertEqual(rid,7);self.assertEqual([x['name'] for x in assets],[P['jar'],'SHA256SUMS'])
        # Release target_commitish can say main for a different maintenance branch; only Git tag matters.
        f.release['target_commitish']='unrelated';m.published_assets(f,P)
    def test_wrong_tag_draft_or_prerelease_fail(self):
        f=FakeGH();f.ref['object']['sha']='b'*40
        with self.assertRaises(m.Refused):m.published_assets(f,P)
        for k,bad in {'draft':True,'prerelease':True,'tag_name':'wrong','published_at':None}.items():
            f=FakeGH();f.release[k]=bad
            with self.subTest(k=k),self.assertRaises(m.Refused):m.published_assets(f,P)
    def test_asset_metadata_fail_closed(self):
        for k,bad in {'digest':'sha256:'+'x'*64,'browser_download_url':'https://example.com/jar','state':'new','size':0}.items():
            f=FakeGH();f.release['assets'][0][k]=bad
            with self.subTest(k=k),self.assertRaises(m.Refused):m.published_assets(f,P)
        f=FakeGH();f.release['assets'].append(copy.deepcopy(f.release['assets'][0]))
        with self.assertRaises(m.Refused):m.published_assets(f,P)
        f=FakeGH();f.release['assets'].pop()
        with self.assertRaises(m.Refused):m.published_assets(f,P)
    def test_exact_sha256sums(self):
        data=b'fixture jar';p=dict(P,digest=m.sha256(data));sums=f"{p['digest']}  {p['jar']}\n".encode();m.verify_checksum(p,data,sums)
        for invalid in [sums+b'other\n',sums.replace(p['jar'].encode(),b'wrong.jar'),sums.rstrip(),b'bad']:
            with self.subTest(invalid=invalid),self.assertRaises(m.Refused):m.verify_checksum(p,data,invalid)
        with self.assertRaises(m.Refused):m.verify_checksum(p,data+b'!',sums)
    def test_project_identity_dependencies_and_duplicate(self):
        f=FakeMR();m.destination(f,P,b'fixture')
        for k,bad in {'id':'wrong','slug':'wrong','title':'Mentalitys | Custom Enchantments','status':'draft','loaders':['forge'],'game_versions':['1.20.1'],'source_url':'https://github.com/other/repo','license':{'id':'MIT'},'client_side':'optional','server_side':'optional'}.items():
            f=FakeMR();f.project[k]=bad
            with self.subTest(k=k),self.assertRaises(m.Refused):m.destination(f,P,b'fixture')
        f=FakeMR();f.deps['P7dR8mSH']['game_versions']=[]
        with self.assertRaises(m.Refused):m.destination(f,P,b'fixture')
        f=FakeMR();f.versions=[{'version_number':P['number']}]
        with self.assertRaises(m.Refused):m.destination(f,P,b'fixture')
        f=FakeMR();f.versions=[{'version_number':'old','files':[{'hashes':{'sha512':hashlib.sha512(b'fixture').hexdigest()}}]}]
        with self.assertRaises(m.Refused):m.destination(f,P,b'fixture')
    def test_payload_exact_prior_conventions(self):
        d=m.payload(P,'Player notes'); self.assertEqual(d['name'],'Mentalitys | Custom Enchants 3.3.0');self.assertEqual(d['project_id'],m.PROJECT)
        self.assertEqual((d['game_versions'],d['loaders'],d['version_type'],d['status'],d['featured']),(['1.21.11'],['fabric'],'release','listed',False))
        self.assertEqual({x['project_id']:x['dependency_type'] for x in d['dependencies']},{'P7dR8mSH':'required','9s6osm5g':'required','mOgUt4GM':'optional'})
    def test_reviewed_notes_all_targets(self):
        for mc,(commit,digest) in m.PINS_330.items():
            p=m.plan(dict(ENV,RELEASE_MC=mc,EXPECTED_COMMIT=commit,EXPECTED_JAR_SHA256=digest));notes=m.reviewed_changelog(p)
            self.assertIn(f'Minecraft {mc}',notes); self.assertNotIn('CI',notes); self.assertIn('Lumberjack',notes)
        with self.assertRaises(m.Refused):m.reviewed_changelog(dict(P,version='9.9.9'))
    def test_create_version_one_multipart_post(self):
        mr=m.Modrinth('test-token'); metadata=m.payload(P,'notes')
        with patch.object(mr,'request') as request:
            mr.create_version(metadata,P['jar'],b'jar fixture')
            self.assertEqual(request.call_count,1);args,kw=request.call_args;self.assertEqual(args,('/version',));self.assertIn('multipart/form-data; boundary=',kw['content_type']);self.assertIn(b'jar fixture',kw['data']);self.assertIn(P['number'].encode(),kw['data'])
    def test_created_result_exact(self):
        data=b'fixture';res=dict(m.payload(P,'notes'),id='abcdefgh',files=[{'filename':P['jar'],'primary':True,'size':len(data),
              'hashes':{'sha1':hashlib.sha1(data).hexdigest(),'sha512':hashlib.sha512(data).hexdigest()}}]);m.verify_created(P,res,data,'notes')
        for k,bad in {'project_id':'wrong','loaders':['forge'],'game_versions':['other'],'status':'draft','files':[],'dependencies':[],'changelog':'different'}.items():
            r=dict(res,**{k:bad})
            with self.subTest(k=k),self.assertRaises(m.Refused):m.verify_created(P,r,data,'notes')
        self.assertEqual(m.verify_created(P,res,data,'notes',expected_id='abcdefgh'),'abcdefgh')
        with self.assertRaises(m.Refused):m.verify_created(P,res,data,'notes',expected_id='12345678')
        r=copy.deepcopy(res);r['files'][0]['hashes']['sha512']='bad'
        with self.assertRaises(m.Refused):m.verify_created(P,r,data,'notes')
    def test_readback_failure_never_repeats_post(self):
        from unittest.mock import Mock
        client=Mock();client.create_version.return_value={};client.get.side_effect=m.Refused('read failed')
        assets=(7,[{'name':'jar'},{'name':'sum'}])
        with patch.object(m,'plan',return_value=P),patch.object(m,'reviewed_changelog',return_value='notes'),patch.object(m,'GitHub'),patch.object(m,'Modrinth',return_value=client),patch.object(m,'published_assets',return_value=assets),patch.object(m,'download_asset',return_value=b'fixture'),patch.object(m,'verify_checksum'),patch.object(m,'verify_jar'),patch.object(m,'destination'),patch.object(m,'verify_created',return_value='abcdefgh'):
            self.assertEqual(m.main(),1)
        client.create_version.assert_called_once();client.get.assert_called_once_with('/version/abcdefgh')

    def test_trusted_jar_verifier_integration_fixture(self):
        # Synthetic packaging fixture; no real game/build, same verifier as published CI.
        source=m.ROOT; fixtures=source/'.github/scripts/legacy-fixtures'; props=(fixtures/'gradle.properties').read_bytes();lic=(source/'LICENSE').read_bytes();verifier=(source/'.github/scripts/legacy-trusted/verify.py').read_bytes()
        mod=json.loads((fixtures/'fabric.mod.json').read_text().replace('${version}','3.3.0'))
        def jar_bytes(meta):
            o=io.BytesIO()
            with zipfile.ZipFile(o,'w') as z:
                z.writestr('fabric.mod.json',json.dumps(meta));z.writestr('LICENSE_custom-enchants',lic)
                for name in ('META-INF/MANIFEST.MF','assets/custom-enchants/icon.png','assets/custom-enchants/lang/en_us.json','assets/custom-enchants/lang/ru_ru.json','custom-enchants.mixins.json','custom-enchants.client.mixins.json'):z.writestr(name,b'x')
                for classes in meta['entrypoints'].values():
                    for cls in classes:z.writestr(cls.replace('.','/')+'.class',b'\xca\xfe\xba\xbe\x00\x00\x00\x41')
            return o.getvalue()
        lookup={'gradle/verification/verify.py':verifier,'gradle.properties':props,'LICENSE':lic}
        with tempfile.TemporaryDirectory() as t,patch.object(m,'git_bytes',side_effect=lambda sha,path:lookup[path]):
            m.verify_jar(P,jar_bytes(mod),pathlib.Path(t))
            with self.assertRaises(m.Refused):m.verify_jar(P,jar_bytes(dict(mod,version='wrong')),pathlib.Path(t))

if __name__=='__main__':unittest.main()
