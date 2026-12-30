"""Read/write-free fixtures for the centralized release guard."""
import copy
import io
import pathlib
import tempfile
import unittest
import zipfile
from unittest.mock import patch
import release_draft as r

SHA = "a" * 40
ENV = {"GITHUB_REPOSITORY":r.REPO, "GITHUB_EVENT_NAME":"workflow_dispatch", "GITHUB_REF":"refs/heads/main",
       "GITHUB_ACTOR":r.OWNER, "TRIGGERING_ACTOR":r.OWNER, "OWNER_APPROVED":"true", "RELEASE_BRANCH":"main",
       "RELEASE_VERSION":"3.3.0", "EXPECTED_COMMIT":SHA, "CI_RUN_ID":"123"}
P = r.plan(ENV)


class Fake:
    def __init__(self):
        self.run = {"id":123,"event":"push","status":"completed","conclusion":"success","head_sha":SHA,
                    "head_branch":"main","repository":{"full_name":r.REPO},"head_repository":{"full_name":r.REPO},
                    "workflow_id":5,"path":r.WORKFLOW,"run_attempt":1}
        self.jobs = [{"name":"validate","status":"completed","conclusion":"success","head_sha":SHA,
                      "steps":[{"name":s,"status":"completed","conclusion":"success"} for s in r.REQUIRED_STEPS]}]
        self.artifacts = [{"name":P["artifact"],"id":9,"expired":False,"size_in_bytes":100,"digest":"sha256:"+"b"*64,
                           "workflow_run":{"id":123,"head_sha":SHA,"head_branch":"main"}}]
        self.branch = {"name":"main","commit":{"sha":SHA}}
        self.ref = {"ref":"refs/tags/"+P["tag"],"object":{"type":"commit","sha":SHA}}
        self.tag_objects = {}
        self.releases = []
    def get(self,path):
        if path=="/actions/workflows/ci.yml": return {"id":5,"path":r.WORKFLOW}
        if path=="/actions/runs/123": return self.run
        if path=="/branches/main": return self.branch
        if path.startswith("/git/ref/tags/"):
            if self.ref is None: raise r.ApiError(404)
            return self.ref
        if path.startswith("/git/tags/"): return self.tag_objects[path.rsplit('/',1)[1]]
        raise AssertionError(path)
    def pages(self,path,key=None):
        if key=="jobs": return self.jobs
        if key=="artifacts": return self.artifacts
        if path=="/releases": return self.releases
        raise AssertionError(path)


class GuardTests(unittest.TestCase):
    def test_artifact_names_and_tags(self):
        for branch,jar,tag,artifact in (("main","custom-enchants-3.3.0-mc1.21.11.jar","v3.3.0-mc1.21.11","custom-enchants-3.3.0-mc1.21.11-java21"),
              ("3.3/1.21.1","custom-enchants-3.3.0-mc1.21.1.jar","v3.3.0-mc1.21.1","custom-enchants-3.3.0-mc1.21.1-java21"),
              ("3.3/1.20.1","custom-enchants-3.3.0.jar","v3.3.0","custom-enchants-3.3.0-mc1.20.1-java17")):
            p=r.plan(dict(ENV,RELEASE_BRANCH=branch)); self.assertEqual((p['jar'],p['tag'],p['artifact']),(jar,tag,artifact))
    def test_dispatch_and_owner_approval(self):
        for k,bad in {"GITHUB_REPOSITORY":"other/repo","GITHUB_EVENT_NAME":"push","GITHUB_REF":"refs/heads/other","GITHUB_ACTOR":"other","TRIGGERING_ACTOR":"other","OWNER_APPROVED":"false","RELEASE_BRANCH":"wiki","RELEASE_VERSION":"3.3;exit","EXPECTED_COMMIT":"main","CI_RUN_ID":"0"}.items():
            with self.subTest(key=k),self.assertRaises(r.Refused): r.plan(dict(ENV,**{k:bad}))
    def test_current_branch(self):
        f=Fake();r.current_branch(f,P);f.branch['commit']['sha']='b'*40
        with self.assertRaises(r.Refused):r.current_branch(f,P)
    def test_run_success_exact(self):
        f=Fake(); self.assertEqual(r.validated_run(f,P),1)
        f.run['event']='workflow_dispatch';self.assertEqual(r.validated_run(f,P),1)
    def test_rerun_rejected(self):
        f=Fake(); f.run["run_attempt"]=2
        with self.assertRaises(r.Refused):r.validated_run(f,P)
    def test_run_identity_and_status(self):
        for k,v in {"workflow_id":8,"path":".github/workflows/other.yml","head_sha":"b"*40,"head_branch":"other","conclusion":"failure","status":"in_progress","event":"pull_request","repository":{"full_name":"fork/repo"},"head_repository":{"full_name":"fork/repo"}}.items():
            f=Fake();f.run[k]=v
            with self.subTest(k=k),self.assertRaises(r.Refused):r.validated_run(f,P)
    def test_every_gate_must_pass(self):
        for gate in r.REQUIRED_STEPS:
            f=Fake(); next(s for s in f.jobs[0]['steps'] if s['name']==gate)['conclusion']='skipped'
            with self.subTest(gate=gate),self.assertRaises(r.Refused):r.validated_run(f,P)
    def test_ambiguous_job(self):
        f=Fake();f.jobs.append(copy.deepcopy(f.jobs[0]))
        with self.assertRaises(r.Refused):r.validated_run(f,P)
    def test_exact_artifact(self):
        f=Fake();self.assertEqual(r.exact_artifact(f,P)['id'],9)
        for k,v in {"name":"wrong","expired":True,"digest":None,"size_in_bytes":0,"workflow_run":{"id":999}}.items():
            f=Fake();f.artifacts[0][k]=v
            with self.subTest(k=k),self.assertRaises(r.Refused):r.exact_artifact(f,P)
        f=Fake();f.artifacts.append(copy.deepcopy(f.artifacts[0]))
        with self.assertRaises(r.Refused):r.exact_artifact(f,P)
    def archive(self,entries):
        o=io.BytesIO()
        with zipfile.ZipFile(o,'w') as z:
            for name,data in entries:z.writestr(name,data)
        return o.getvalue()
    def test_artifact_zip_exact_digest_and_entry(self):
        data=self.archive([(P['jar'],b'jar bytes')]);a={'digest':'sha256:'+r.sha256(data)}
        self.assertEqual(r.jar_from_archive(data,a,P),b'jar bytes')
        with self.assertRaises(r.Refused):r.jar_from_archive(data,{'digest':'sha256:'+'x'*64},P)
        for entries in [[('../'+P['jar'],b'x')],[(P['jar'],b'x'),('extra',b'x')],[('other.jar',b'x')],[]]:
            data=self.archive(entries)
            with self.subTest(entries=entries),self.assertRaises(r.Refused):r.jar_from_archive(data,{'digest':'sha256:'+r.sha256(data)},P)
    def test_existing_owner_tag_lightweight_and_annotated(self):
        f=Fake();r.unused_destination(f,P)
        tag_sha='b'*40;f.ref['object']={'type':'tag','sha':tag_sha};f.tag_objects[tag_sha]={'sha':tag_sha,'object':{'type':'commit','sha':SHA}}
        r.unused_destination(f,P)
    def test_missing_or_wrong_tag(self):
        f=Fake();f.ref=None
        with self.assertRaises(r.Refused):r.unused_destination(f,P)
        f=Fake();f.ref['object']['sha']='b'*40
        with self.assertRaises(r.Refused):r.unused_destination(f,P)
    def test_existing_release_or_draft_refused(self):
        for draft in (True,False):
            f=Fake();f.releases=[{'tag_name':P['tag'],'draft':draft}]
            with self.assertRaises(r.Refused):r.unused_destination(f,P)
    def test_create_draft_command_and_result_only(self):
        with tempfile.TemporaryDirectory() as temp:
            jar=pathlib.Path(temp)/P['jar'];sums=pathlib.Path(temp)/'SHA256SUMS';jar.write_bytes(b'jar');sums.write_bytes(b'sum')
            f=Fake();f.releases=[{'id':11,'tag_name':P['tag'],'draft':True,'assets':[{'name':x.name,'state':'uploaded','size':len(x.read_bytes()),'digest':'sha256:'+r.sha256(x.read_bytes())} for x in (jar,sums)]}]
            with patch.object(r.subprocess,'run') as command:
                command.return_value.returncode=0;r.create_draft(f,P,jar,sums,'notes');call=command.call_args.args[0]
            self.assertEqual(call[:4],['gh','release','create',P['tag']]);self.assertIn('--draft',call);self.assertIn('--verify-tag',call);self.assertIn('--latest=false',call);self.assertNotIn('--clobber',call);self.assertNotIn('--target',call)
    def test_no_retry_partial_write(self):
        with tempfile.TemporaryDirectory() as temp:
            jar=pathlib.Path(temp)/P['jar'];sums=pathlib.Path(temp)/'SHA256SUMS';jar.write_bytes(b'jar');sums.write_bytes(b'sum')
            with patch.object(r.subprocess,'run') as command:
                command.return_value.returncode=1
                with self.assertRaises(r.Refused):r.create_draft(Fake(),P,jar,sums,'notes')
                self.assertEqual(command.call_count,1)

if __name__=='__main__':unittest.main()
