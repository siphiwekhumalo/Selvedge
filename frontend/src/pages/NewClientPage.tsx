import { Link, useNavigate } from 'react-router-dom';
import { ClientForm } from '../components/ClientForm';

export function NewClientPage() {
  const navigate = useNavigate();
  return (
    <div className="page">
      <div className="crumbs">
        <Link to="/clients">Clients</Link> / New
      </div>
      <div className="page-head">
        <div>
          <h1>New client</h1>
          <div className="sub">Only first and last name are required now; complete the rest during the fact find.</div>
        </div>
      </div>
      <ClientForm onSaved={(c) => navigate(`/clients/${c.id}`, { replace: true })} onCancel={() => navigate('/clients')} />
    </div>
  );
}
