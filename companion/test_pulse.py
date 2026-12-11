import unittest
from pulse import claude_snapshot,codex_snapshot
class TestSnapshots(unittest.TestCase):
    def test_claude(self):
        s=claude_snapshot({'rate_limits':{'five_hour':{'used_percentage':35,'resets_at':1234},'seven_day':{'used_percentage':67,'resets_at':6789}},'token':'secret'},100)
        self.assertEqual(s,{'session':{'used':35,'reset':1234},'weekly':{'used':67,'reset':6789},'observed_at':100})
    def test_codex(self):
        s=codex_snapshot({'rateLimits':{'primary':{'usedPercent':25,'resetsAt':1234,'windowDurationMins':300},'secondary':{'usedPercent':50,'resetsAt':6789,'windowDurationMins':10080}}},100)
        self.assertEqual(s['session']['used'],25);self.assertEqual(s['weekly']['reset'],6789)
    def test_missing(self):
        self.assertEqual(claude_snapshot({}),{});self.assertIn('error',codex_snapshot({}))
    def test_invalid(self):
        self.assertEqual(claude_snapshot({'rate_limits':{'five_hour':{'used_percentage':105}}}),{})
    def test_not_session(self):
        self.assertIn('error',codex_snapshot({'rateLimits':{'primary':{'usedPercent':25,'windowDurationMins':15}}}))

class TestAccounts(unittest.TestCase):
    def test_multi(self):
        import pulse, tempfile, json
        from pathlib import Path
        from unittest.mock import patch
        with tempfile.TemporaryDirectory() as d, patch.object(pulse,'HOME',Path(d)):
            for n in range(6):
                (Path(d)/f'claude-account{n}.json').write_text(json.dumps({'session':{'used':n*10,'reset':9999},'observed_at':100,'token':'private'}))
            result=pulse.State().payload()
            self.assertEqual(result['schema'],2)
            self.assertEqual(len(result['accounts']),7)
            self.assertEqual(len({a['id'] for a in result['accounts']}),7)
            self.assertNotIn('private',json.dumps(result))
            self.assertEqual(result['accounts'][5]['session']['used'],50)
    def test_profile_validation(self):
        from pulse import profile_id
        with self.assertRaises(ValueError):profile_id('../other')
        self.assertEqual(profile_id('work-1'),'work-1')

class TestAuth(unittest.TestCase):
    def test_account_identity(self):
        from pulse import account_identity
        self.assertEqual(account_identity({'account':None}),{'auth_state':'signed_out'})
        self.assertEqual(account_identity({'account':{'type':'apiKey','apiKey':'private'}}),{'auth_state':'other_auth'})
        self.assertEqual(account_identity({'account':{'type':'chatgpt','email':'a@example.com','planType':'plus','token':'private'}}),{'auth_state':'signed_in','email':'a@example.com','plan':'plus'})
    def test_device_details(self):
        from pulse import device_details
        d={'verificationUrl':'https://auth.openai.com/codex/device','userCode':'ABCD-1234','loginId':'test','token':'private'}
        self.assertEqual(device_details(d),({'state':'pending','verification_url':d['verificationUrl'],'user_code':'ABCD-1234'},'test'))
        with self.assertRaises(ValueError):device_details({**d,'verificationUrl':'https://example.com'})
    def test_disabled(self):
        from pulse import Login,State
        l=Login(State());self.assertEqual(l.start(),{'state':'disabled'})
    def test_claude_auth(self):
        from pulse import claude_auth_status
        self.assertEqual(claude_auth_status({'authMethod':'claude.ai'},0),'signed_in')
        self.assertEqual(claude_auth_status({'authMethod':'none'},1),'signed_out')
        self.assertEqual(claude_auth_status({'authMethod':'api_key'},0),'other_auth')
        self.assertEqual(claude_auth_status({},0),'unknown')
    def test_login_success_and_existing_account(self):
        from pulse import Login,State
        from unittest.mock import MagicMock,patch
        for already in (False,True):
            state=State();rpc=MagicMock();rpc.__enter__.return_value=rpc
            rpc.read_account.return_value={'auth_state':'signed_in' if already else 'signed_out'}
            rpc.request.return_value={'verificationUrl':'https://auth.openai.com/codex/device','userCode':'ABCD-1234','loginId':'test'}
            rpc.pending=[{'method':'account/login/completed','params':{'loginId':'test','success':True}}]
            rpc.snapshot.return_value={'auth_state':'signed_in','email':'a@example.com'}
            with patch('pulse.CodexRPC',return_value=rpc):
                l=Login(state,True);l.work()
            self.assertEqual(l.status()['state'],'already_connected' if already else 'connected')
            self.assertEqual(state.codex['email'],'a@example.com')
            if already:rpc.request.assert_not_called()
    def test_login_cancel(self):
        from pulse import Login,State
        from unittest.mock import MagicMock,patch
        rpc=MagicMock();rpc.__enter__.return_value=rpc
        with patch('pulse.CodexRPC',return_value=rpc):
            l=Login(State(),True);l.stop();l.work()
        self.assertEqual(l.status()['state'],'cancelled');rpc.request.assert_not_called()
    def test_identity_recheck(self):
        from pulse import CodexRPC
        from unittest.mock import MagicMock
        rpc=CodexRPC();rpc.read_account=MagicMock(side_effect=[{'auth_state':'signed_in','email':'a@example.com'},{'auth_state':'signed_in','email':'b@example.com'}]);rpc.request=MagicMock(return_value={})
        self.assertEqual(rpc.snapshot()['auth_state'],'unknown')

if __name__=="__main__":unittest.main()
