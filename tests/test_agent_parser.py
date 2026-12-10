import json
import os
import tempfile
import unittest
from unittest.mock import patch

from agent import SentinelAgent


class AgentLogParserAndSpoolTest(unittest.TestCase):
    def setUp(self):
        self.tmpdir = tempfile.TemporaryDirectory()
        self.log_file = os.path.join(self.tmpdir.name, "auth.log")
        with open(self.log_file, "w", encoding="utf-8") as f:
            f.write("")
        self.agent = SentinelAgent(
            backend_url="http://127.0.0.1:8080",
            agent_key="unit-test-key",
            log_path=self.log_file,
            hostname="ubuntu-prod-01",
            spool_dir=os.path.join(self.tmpdir.name, "spool"),
        )

    def tearDown(self):
        self.tmpdir.cleanup()

    def test_parses_ubuntu_2204_failed_password_without_simulated_tag(self):
        line = "May 12 14:22:05 ubuntu-prod-01 sshd[1234]: Failed password for ubuntu from 203.0.113.55 port 51236 ssh2\n"
        ev = self.agent.parse_log_line(line, 1, 100, 0)
        self.assertIsNotNone(ev)
        self.assertEqual(ev["eventType"], "AUTH_LOGIN_FAILED")
        self.assertEqual(ev["source"], "LINUX_AUTH_LOG")
        self.assertEqual(ev["username"], "ubuntu")
        self.assertEqual(ev["sourceIp"], "203.0.113.55")
        self.assertEqual(ev["hostName"], "ubuntu-prod-01")
        self.assertEqual(ev["correlationKey"], "ubuntu@ubuntu-prod-01")

    def test_parses_ubuntu_2204_invalid_user_without_simulated_tag(self):
        line = "May 12 14:22:01 ubuntu-prod-01 sshd[1234]: Failed password for invalid user admin from 198.51.100.77 port 51234 ssh2\n"
        ev = self.agent.parse_log_line(line, 1, 100, 128)
        self.assertIsNotNone(ev)
        self.assertEqual(ev["eventType"], "AUTH_LOGIN_FAILED")
        self.assertEqual(ev["source"], "LINUX_AUTH_LOG")
        self.assertEqual(ev["username"], "admin")
        self.assertEqual(ev["sourceIp"], "198.51.100.77")

    def test_parses_ubuntu_2204_accepted_ssh_login(self):
        line = "May 12 14:22:10 ubuntu-prod-01 sshd[1235]: Accepted password for deploy from 192.0.2.15 port 44122 ssh2\n"
        ev = self.agent.parse_log_line(line, 1, 100, 256)
        self.assertIsNotNone(ev)
        self.assertEqual(ev["eventType"], "AUTH_LOGIN_SUCCESS")
        self.assertEqual(ev["source"], "LINUX_AUTH_LOG")
        self.assertEqual(ev["severity"], "INFO")
        self.assertEqual(ev["username"], "deploy")
        self.assertEqual(ev["sourceIp"], "192.0.2.15")

    def test_parses_ubuntu_2204_sudo_command(self):
        line = "May 12 14:23:01 ubuntu-prod-01 sudo:   deploy : TTY=pts/0 ; PWD=/home/deploy ; USER=root ; COMMAND=/usr/bin/cat /etc/shadow\n"
        ev = self.agent.parse_log_line(line, 1, 100, 512)
        self.assertIsNotNone(ev)
        self.assertEqual(ev["eventType"], "PRIVILEGE_ELEVATION")
        self.assertEqual(ev["source"], "LINUX_AUTH_LOG")
        self.assertEqual(ev["severity"], "HIGH")
        self.assertEqual(ev["username"], "deploy")
        self.assertIsNone(ev["sourceIp"])
        payload = json.loads(ev["rawPayload"])
        self.assertEqual(payload["command"], "/usr/bin/cat /etc/shadow")

    def test_simulated_prefix_tags_event_as_simulated(self):
        line = "[SIMULATED] May 12 14:22:01 linux-prod-01 sshd[4321]: Failed password for invalid user visitor from 192.168.1.15 port 33210 ssh2\n"
        ev = self.agent.parse_log_line(line, 1, 100, 640)
        self.assertIsNotNone(ev)
        self.assertEqual(ev["source"], "SIMULATED")

    def test_deterministic_event_id_on_same_coordinates(self):
        id1 = self.agent.generate_event_id(10, 200, 1024)
        id2 = self.agent.generate_event_id(10, 200, 1024)
        id3 = self.agent.generate_event_id(10, 200, 1025)
        self.assertEqual(id1, id2)
        self.assertNotEqual(id1, id3)

    def test_spool_preserves_on_5xx_flushes_on_2xx_and_dead_letters_on_4xx(self):
        ev = self.agent.parse_log_line(
            "May 12 14:22:10 ubuntu-prod-01 sshd[1235]: Accepted password for deploy from 192.0.2.15 port 44122 ssh2\n",
            1, 100, 0
        )
        self.agent.append_spool_events([ev])
        self.assertTrue(os.path.exists(self.agent.spool_file))

        # 503 preserves spool
        with patch.object(self.agent, "send_request", return_value=(503, {"error": "down"})):
            self.agent.flush_spool()
        with open(self.agent.spool_file, "r", encoding="utf-8") as f:
            self.assertEqual(len(f.readlines()), 1)

        # 400 moves valid payload to dead_letter.jsonl and clears spool
        with patch.object(self.agent, "send_request", return_value=(400, {"error": "bad payload"})):
            self.agent.flush_spool()
        with open(self.agent.spool_file, "r", encoding="utf-8") as f:
            self.assertEqual(len(f.readlines()), 0)
        with open(self.agent.dead_letter_file, "r", encoding="utf-8") as f:
            self.assertEqual(len(f.readlines()), 1)

        # 200 clears valid event without dead-lettering
        self.agent.append_spool_events([ev])
        with patch.object(self.agent, "send_request", return_value=(200, {"ingested": 1})):
            self.agent.flush_spool()
        with open(self.agent.spool_file, "r", encoding="utf-8") as f:
            self.assertEqual(len(f.readlines()), 0)


if __name__ == "__main__":
    unittest.main()
