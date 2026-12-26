"""Run with python server/test_collaboration.py. Uses a disposable database."""
import base64
import os
import tempfile
import unittest
from unittest.mock import patch


class CollaborationTests(unittest.TestCase):
    def test_membership_and_revision_rules(self):
        with tempfile.TemporaryDirectory() as directory, patch.dict(os.environ, {"DATA_DIR": directory}):
            import app
            with patch.object(app, "DATABASE_PATH", os.path.join(directory, "qa.db")), patch.object(app, "send_invite_email", return_value=False):
                app.initialize_database()
                users = [dict(uid=i, email=i + "@gmail.com", display_name=i, google_sub=i)
                         for i in ["qaowner", "qatraveler", "qaother"]]
                with app.database() as db:
                    for user in users:
                        db.execute("INSERT INTO users(uid,email,display_name,google_sub,created_at) VALUES(:uid,:email,:display_name,:google_sub,1)", user)
                owner, guest, other = users
                request = app.CreateTripRequest(title="QA", snapshot="{}", operation_id="retry")
                trip = app.create_trip(request, owner)["id"]
                self.assertEqual(app.create_trip(request, owner)["id"], trip)
                self.assertFalse(app.catalog(guest)["trips"])

                def invite():
                    return app.create_invite(trip, app.InviteRequest(email=guest["email"], role="viewer"), owner)["id"]

                def legacy(value):
                    return base64.urlsafe_b64encode(value.encode()).decode().rstrip("=")

                req = app.InviteRequest(email=guest["email"], role="editor")
                with self.assertRaises(app.HTTPException) as forbidden:
                    app.create_invite(legacy(trip), req, other)
                self.assertEqual(forbidden.exception.status_code, 403)
                saved = app.create_invite(legacy(trip), req, owner)
                self.assertEqual(app.create_invite(trip, req, owner)["id"], saved["id"])
                inbox = app.list_my_invites(guest)["invites"]
                self.assertEqual([(i["tripId"], i["role"]) for i in inbox], [(trip, "editor")])
                self.assertEqual(app.accept_invite(legacy(saved["id"]), guest)["role"], "editor")
                self.assertEqual(app.download_trip(trip, guest)["id"], trip)
                app.remove_member(trip, guest["uid"], owner)

                for _ in range(2):
                    app.decline_invite(invite(), guest)
                invitation = invite()
                with self.assertRaises(app.HTTPException) as wrong_user:
                    app.accept_invite(invitation, other)
                self.assertEqual(wrong_user.exception.status_code, 403)
                self.assertEqual(app.accept_invite(invitation, guest)["role"], "viewer")
                edit = app.UpdateTripRequest(title="QA", snapshot="{}", revision=1)
                with self.assertRaises(app.HTTPException) as viewer:
                    app.update_trip(trip, edit, guest)
                self.assertEqual(viewer.exception.status_code, 403)
                app.set_permission(trip, guest["uid"], app.PermissionRequest(role="editor"), owner)
                self.assertEqual(app.update_trip(trip, edit, guest)["revision"], 2)
                with self.assertRaises(app.HTTPException) as stale:
                    app.update_trip(trip, edit, owner)
                self.assertEqual(stale.exception.status_code, 409)
                app.remove_member(trip, guest["uid"], owner)
                self.assertFalse(app.catalog(guest)["trips"])
                self.assertEqual(app.accept_invite(invite(), guest)["role"], "viewer")


if __name__ == "__main__":
    unittest.main()
