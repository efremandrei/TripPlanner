"""Run with python server/test_collaboration.py. Uses a disposable database."""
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
